#!/usr/bin/env python3
"""Upload one verified, signed Whereday bundle to a Google Play testing track.

Uses the Play Developer API (androidpublisher v3) in one edit:
edits.insert -> edits.bundles.upload -> edits.tracks.update (completed) -> edits.commit.
If any step after insert fails, the edit is deleted so nothing half-made is left behind.

The OAuth access token is read from the PLAY_ACCESS_TOKEN environment variable (the CI job gets a short-lived
token from GitHub OIDC Workload Identity). It is never printed or passed on the command line.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import sys
import urllib.error
import urllib.parse
import urllib.request

API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications"
UPLOAD_API = "https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications"
PACKAGE = "com.bontecou.whereday"
TRACKS = ("internal",)
MAX_VERSION_CODE = 2_100_000_000
MAX_RELEASE_NOTES = 500


class PlayError(RuntimeError):
    pass


def validate(version_code, version_name, release_notes, track):
    if not re.fullmatch(r"[1-9][0-9]{0,9}", str(version_code)) or int(version_code) > MAX_VERSION_CODE:
        raise ValueError("version_code must be a positive integer <= 2100000000")
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version_name):
        raise ValueError("version_name must be MAJOR.MINOR.PATCH")
    if len(release_notes) > MAX_RELEASE_NOTES:
        raise ValueError(f"release_notes must be at most {MAX_RELEASE_NOTES} characters (got {len(release_notes)})")
    if track not in TRACKS:
        raise ValueError(f"track must be one of {', '.join(TRACKS)}")
    return int(version_code)


def track_release(version_code, version_name, release_notes):
    release = {"name": version_name, "versionCodes": [str(version_code)], "status": "completed"}
    if release_notes.strip():
        release["releaseNotes"] = [{"language": "en-US", "text": release_notes.strip()}]
    return release


class Client:
    def __init__(self, token, package=PACKAGE, opener=urllib.request.urlopen):
        if not token:
            raise ValueError("PLAY_ACCESS_TOKEN is empty")
        self.token = token
        self.package = package
        self.opener = opener

    def request(self, method, url, body=None, content_type="application/json", timeout=120):
        if isinstance(body, (dict, list)):
            body = json.dumps(body).encode()
        request = urllib.request.Request(url, data=body, method=method)
        request.add_header("Authorization", f"Bearer {self.token}")
        if body is not None:
            request.add_header("Content-Type", content_type)
        try:
            with self.opener(request, timeout=timeout) as response:
                text = response.read().decode() or "{}"
        except urllib.error.HTTPError as error:
            detail = error.read().decode(errors="replace")[:2000].replace(self.token, "[redacted]")
            raise PlayError(f"{method} {self.redact(url)} failed with HTTP {error.code}: {detail}") from None
        return json.loads(text)

    def redact(self, url):
        return url.split("?", 1)[0]

    def edit_url(self, edit_id, suffix=""):
        return f"{API}/{urllib.parse.quote(self.package)}/edits/{urllib.parse.quote(edit_id)}{suffix}"

    def insert_edit(self):
        edit = self.request("POST", f"{API}/{urllib.parse.quote(self.package)}/edits", {})
        if not edit.get("id"):
            raise PlayError("edits.insert returned no edit id")
        return edit["id"]

    def upload_bundle(self, edit_id, data):
        url = (f"{UPLOAD_API}/{urllib.parse.quote(self.package)}/edits/{urllib.parse.quote(edit_id)}/bundles"
               "?uploadType=media")
        return self.request("POST", url, data, content_type="application/octet-stream", timeout=900)

    def update_track(self, edit_id, track, release):
        return self.request("PUT", self.edit_url(edit_id, f"/tracks/{track}"), {"track": track, "releases": [release]})

    def commit(self, edit_id):
        return self.request("POST", self.edit_url(edit_id, ":commit"))

    def delete_edit(self, edit_id):
        self.request("DELETE", self.edit_url(edit_id))


def publish(client, bundle, version_code, version_name, release_notes, track):
    data = Path(bundle).read_bytes()
    digest = hashlib.sha256(data).hexdigest()
    edit_id = client.insert_edit()
    try:
        uploaded = client.upload_bundle(edit_id, data)
        if str(uploaded.get("versionCode")) != str(version_code):
            raise PlayError(f"Play read versionCode {uploaded.get('versionCode')} from the bundle, expected {version_code}")
        if uploaded.get("sha256") and uploaded["sha256"].lower() != digest:
            raise PlayError("Play's SHA-256 for the uploaded bundle differs from the local file")
        release = track_release(version_code, version_name, release_notes)
        client.update_track(edit_id, track, release)
        client.commit(edit_id)
    except BaseException:
        try:
            client.delete_edit(edit_id)
        except Exception as cleanup:  # The original failure matters more; the edit expires on its own.
            print(f"warning: could not delete Play edit: {cleanup}", file=sys.stderr)
        raise
    return {"packageName": client.package, "versionCode": int(version_code), "versionName": version_name,
            "track": track, "sha256": digest}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--bundle", type=Path, required=True)
    parser.add_argument("--version-code", required=True)
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--release-notes-file", type=Path, help="UTF-8 en-US What's new text; empty file = none")
    parser.add_argument("--track", default="internal")
    parser.add_argument("--package", default=PACKAGE)
    parser.add_argument("--validate-only", action="store_true", help="Check inputs and exit without contacting Play")
    args = parser.parse_args(argv)
    notes = args.release_notes_file.read_text(encoding="utf-8") if args.release_notes_file else ""
    try:
        code = validate(args.version_code, args.version_name, notes, args.track)
    except ValueError as error:
        parser.error(str(error))
    if args.validate_only:
        print("Play release inputs are valid")
        return 0
    client = Client(os.environ.get("PLAY_ACCESS_TOKEN", ""), package=args.package)
    result = publish(client, args.bundle, code, args.version_name, notes, args.track)
    print(f"Uploaded {result['packageName']} {result['versionName']} ({result['versionCode']}) to {result['track']} as completed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
