#!/usr/bin/env python3
"""Offline tests for play_upload.py: a fake opener stands in for the Play Developer API."""
import hashlib
import io
import json
from pathlib import Path
import sys
import tempfile
import unittest
import urllib.error

sys.path.insert(0, str(Path(__file__).resolve().parent))
import play_upload  # noqa: E402


class FakeResponse(io.BytesIO):
    def __enter__(self):
        return self

    def __exit__(self, *exc):
        self.close()


class FakePlay:
    def __init__(self, bundle_bytes, version_code=42, fail_on=None):
        self.calls = []
        self.sha256 = hashlib.sha256(bundle_bytes).hexdigest()
        self.version_code = version_code
        self.fail_on = fail_on

    def __call__(self, request, timeout):
        url, method = request.full_url, request.get_method()
        body = request.data
        self.calls.append((method, url, body, dict(request.header_items())))
        step = self.step(method, url)
        if step == self.fail_on:
            raise urllib.error.HTTPError(url, 403, "Forbidden", {}, io.BytesIO(b'{"error":"denied for secret-token"}'))
        payload = {
            "insert": {"id": "edit-1"},
            "upload": {"versionCode": self.version_code, "sha256": self.sha256},
            "track": {"track": "internal"},
            "commit": {"id": "edit-1"},
            "delete": {},
        }[step]
        return FakeResponse(json.dumps(payload).encode() if payload else b"")

    @staticmethod
    def step(method, url):
        if method == "DELETE":
            return "delete"
        if url.endswith(":commit"):
            return "commit"
        if "/tracks/" in url:
            return "track"
        if "/bundles" in url:
            return "upload"
        return "insert"

    def steps(self):
        return [self.step(method, url) for method, url, _, _ in self.calls]


class PlayUploadTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.bundle = Path(self.directory.name) / "whereday-1.2.3-42.aab"
        self.bundle.write_bytes(b"signed bundle bytes")

    def tearDown(self):
        self.directory.cleanup()

    def publish(self, fake, notes="Fixes and polish."):
        client = play_upload.Client("secret-token", opener=fake)
        return play_upload.publish(client, self.bundle, 42, "1.2.3", notes, "internal")

    def test_publishes_completed_internal_release_in_one_edit(self):
        fake = FakePlay(self.bundle.read_bytes())
        result = self.publish(fake)
        self.assertEqual(fake.steps(), ["insert", "upload", "track", "commit"])
        method, url, body, headers = fake.calls[1]
        self.assertIn("/upload/androidpublisher/v3/applications/com.bontecou.whereday/edits/edit-1/bundles", url)
        self.assertIn("uploadType=media", url)
        self.assertEqual(body, b"signed bundle bytes")
        self.assertEqual(headers["Content-type"], "application/octet-stream")
        self.assertEqual(headers["Authorization"], "Bearer secret-token")
        method, url, body, _ = fake.calls[2]
        self.assertEqual(method, "PUT")
        self.assertTrue(url.endswith("/edits/edit-1/tracks/internal"))
        self.assertEqual(json.loads(body), {"track": "internal", "releases": [{
            "name": "1.2.3", "versionCodes": ["42"], "status": "completed",
            "releaseNotes": [{"language": "en-US", "text": "Fixes and polish."}]}]})
        self.assertEqual(result, {"packageName": "com.bontecou.whereday", "versionCode": 42, "versionName": "1.2.3",
                                  "track": "internal", "sha256": fake.sha256})

    def test_empty_release_notes_are_omitted(self):
        fake = FakePlay(self.bundle.read_bytes())
        self.publish(fake, notes="  \n")
        release = json.loads(fake.calls[2][2])["releases"][0]
        self.assertNotIn("releaseNotes", release)

    def test_failure_after_insert_deletes_edit_and_never_commits(self):
        for failing in ("upload", "track", "commit"):
            with self.subTest(failing=failing):
                fake = FakePlay(self.bundle.read_bytes(), fail_on=failing)
                with self.assertRaises(play_upload.PlayError) as raised:
                    self.publish(fake)
                self.assertNotIn("secret-token", str(raised.exception))
                self.assertEqual(fake.steps()[-1], "delete")
                if failing != "commit":
                    self.assertNotIn("commit", fake.steps())

    def test_rejects_bundle_with_other_version_code(self):
        fake = FakePlay(self.bundle.read_bytes(), version_code=41)
        with self.assertRaisesRegex(play_upload.PlayError, "expected 42"):
            self.publish(fake)
        self.assertEqual(fake.steps(), ["insert", "upload", "delete"])

    def test_rejects_checksum_mismatch(self):
        fake = FakePlay(b"other bytes")
        with self.assertRaisesRegex(play_upload.PlayError, "SHA-256"):
            self.publish(fake)
        self.assertNotIn("commit", fake.steps())

    def test_validates_contract_inputs(self):
        self.assertEqual(play_upload.validate("2100000000", "10.0.1", "x" * 500, "internal"), 2_100_000_000)
        bad = [
            ("0", "1.0.0", "", "internal"),
            ("012", "1.0.0", "", "internal"),
            ("2100000001", "1.0.0", "", "internal"),
            ("12a", "1.0.0", "", "internal"),
            ("1", "1.0", "", "internal"),
            ("1", "1.0.0-beta.1", "", "internal"),
            ("1", "1.0.0", "x" * 501, "internal"),
            ("1", "1.0.0", "", "production"),
        ]
        for case in bad:
            with self.subTest(case=case), self.assertRaises(ValueError):
                play_upload.validate(*case)

    def test_validate_only_cli_does_not_need_a_token(self):
        notes = Path(self.directory.name) / "notes.txt"
        notes.write_text("What's new")
        self.assertEqual(play_upload.main(["--bundle", str(self.bundle), "--version-code", "7",
                                           "--version-name", "1.0.0", "--release-notes-file", str(notes),
                                           "--validate-only"]), 0)
        with self.assertRaises(SystemExit):
            play_upload.main(["--bundle", str(self.bundle), "--version-code", "7", "--version-name", "1.0",
                              "--validate-only"])

    def test_empty_token_is_refused(self):
        with self.assertRaises(ValueError):
            play_upload.Client("")


if __name__ == "__main__":
    unittest.main()
