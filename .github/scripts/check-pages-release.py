#!/usr/bin/env python3
"""Compare a validated Pages artifact with its live canonical site, without writes."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import re
import sys
import time
from http.client import HTTPException
from urllib.error import HTTPError, URLError
from urllib.parse import unquote, urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener, urlopen
import xml.etree.ElementTree as ET


def normalize_html(text):
    def decode(match):
        raw = bytes.fromhex(match[1])
        return bytes(c ^ raw[0] for c in raw[1:]).decode()
    text = re.sub(r'href="/cdn-cgi/l/email-protection#([a-fA-F0-9]+)"', lambda m: 'href="mailto:' + decode(m) + '"', text)
    text = re.sub(r'<span class="__cf_email__" data-cfemail="([a-fA-F0-9]+)">.*?</span>', decode, text)
    text = re.sub(r'<script[^>]*src="/cdn-cgi/scripts/[^"]+/cloudflare-static/email-decode.min.js"[^>]*></script>', '', text)
    # Cloudflare removes the <!--email_off--> markers (#271) that keep its email obfuscation off a link.
    text = re.sub(r'<!--/?email_off-->', '', text)
    return re.sub(r'<script\b(?=[^>]*\bsrc=["\x27]https://static\.cloudflareinsights\.com/beacon\.min\.js(?:/[a-zA-Z0-9_-]+)?["\x27])[^>]*>\s*</script>\s*', '', text, flags=re.I)


def local_page(root, url, origin):
    parsed = urlsplit(url)
    if (parsed.scheme, parsed.netloc) != (urlsplit(origin).scheme, urlsplit(origin).netloc):
        raise ValueError('Sitemap contains a different origin: ' + url)
    if parsed.query or parsed.fragment:
        raise ValueError('Sitemap URL contains a query or fragment: ' + url)
    path = unquote(parsed.path)
    target = root / path.lstrip('/')
    if path.endswith('/'):
        target /= 'index.html'
    elif not target.suffix:
        target = target.with_suffix('.html')
    if not target.resolve().is_relative_to(root.resolve()):
        raise ValueError('Sitemap path escapes the artifact')
    if not target.is_file():
        raise ValueError('Missing artifact page: ' + url)
    return target


# Never-published URLs that crawlers fetched (XML namespace URIs in GPX files).
# marketing/worker.js redirects each to its closest page; keep the two in step.
LEGACY_PATHS = ('/gpx/1.0', '/samples/synthetic-extension')


def fetch(url, accept='text/html', final=False):
    """GET url; with final=True a redirect of any kind fails, as for a sitemap URL."""
    request = Request(url, headers={'Accept': accept, 'User-Agent': 'Pages-release-verification/1.0'})
    with urlopen(request, timeout=30) as response:
        if response.status != 200:
            raise ValueError('Unexpected HTTP status: ' + url)
        if urlsplit(response.geturl()).netloc != urlsplit(url).netloc:
            raise ValueError('Unexpected cross-origin redirect: ' + url)
        if final and response.geturl() != url:
            raise ValueError(f'Sitemap URL redirects: {url} -> {response.geturl()}')
        return response.headers, response.read()


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def redirect(url):
    """Return the status and Location of url's own response, without following it."""
    request = Request(url, method='HEAD', headers={'User-Agent': 'Pages-release-verification/1.0'})
    try:
        with build_opener(NoRedirect).open(request, timeout=30) as response:
            return response.status, response.headers.get('Location')
    except HTTPError as error:
        return error.code, error.headers.get('Location')


def old_urls(url, old_origins):
    """Old-host and .html, index.html or slash forms of a final sitemap URL."""
    path = urlsplit(url).path
    if path == '/':
        paths = ['/', '/index.html']
    elif path.endswith('/'):
        paths = [path, path.rstrip('/'), path + 'index.html']
    else:
        paths = [path, path + '.html', path + '/']
    return [origin + alias for origin in old_origins for alias in paths]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--site', type=Path, required=True)
    parser.add_argument('--base-url', required=True)
    parser.add_argument('--private-tools', action='store_true')
    parser.add_argument('--canonical-origin', help='Production origin when checking a preview')
    parser.add_argument('--preview', action='store_true')
    parser.add_argument('--old-origin', action='append', default=[],
                        help='Retired host whose URLs must answer one 301 to the sitemap URL (repeatable)')
    parser.add_argument('--retry-seconds', type=float, default=0,
                        help='Keep re-running the whole check for up to this long while the live site '
                             'still differs (production aliases update a few seconds after a deploy)')
    args = parser.parse_args()
    if not args.base_url.rstrip('/').startswith('https://'):
        parser.error('Live release checks require verified HTTPS')
    print(retry_until(lambda: verify(args), args.retry_seconds))


def retry_until(check, budget, interval=10, clock=time.monotonic, sleep=time.sleep):
    """Run check until it passes; after budget seconds, raise its last error.

    Only live-content errors are retried: a stale alias still serving the previous
    deployment, a page the new deployment added that is not routed yet, or a
    connection that dropped mid-response. The
    comparison itself is never relaxed, so a real mismatch still fails, just later.
    """
    deadline = clock() + budget
    while True:
        try:
            return check()
        except (ValueError, HTTPError, URLError, HTTPException, ConnectionError, TimeoutError) as error:
            remaining = deadline - clock()
            if remaining <= 0:
                raise
            print(f'Live site not matching yet ({error}); retrying for up to {remaining:.0f}s more', file=sys.stderr)
            sleep(min(interval, remaining))


def verify(args):
    origin = args.base_url.rstrip('/')
    canonical_origin = (args.canonical_origin or origin).rstrip('/')
    urls = [entry.text for entry in ET.parse(args.site / 'sitemap.xml').findall('.//{*}loc')]
    _, live_sitemap = fetch(origin + '/sitemap.xml', 'application/xml')
    live_urls = [entry.text for entry in ET.fromstring(live_sitemap).findall('.//{*}loc')]
    if sorted(urls) != sorted(live_urls):
        raise ValueError('Live sitemap differs from the validated artifact')

    def check(url):
        page = local_page(args.site, url, canonical_origin)
        headers, body = fetch(origin + url.removeprefix(canonical_origin), final=True)
        if headers.get_content_type() != 'text/html':
            raise ValueError('Expected HTML: ' + url)
        if not args.preview and re.search(r'\bnoindex\b', headers.get('X-Robots-Tag', ''), flags=re.I):
            raise ValueError('Canonical URL is noindex: ' + url)
        if normalize_html(body.decode()) != normalize_html(page.read_text()):
            raise ValueError('Live HTML differs from the validated artifact: ' + url)
        canonical = re.findall(r'<link\b[^>]*rel=["\x27]canonical["\x27][^>]*href=["\x27]([^"\x27]+)', body.decode(), re.I)
        if canonical != [url]:
            raise ValueError('Unexpected canonical: ' + url)
    with ThreadPoolExecutor(max_workers=5) as pool:
        list(pool.map(check, urls))
    assets = [p for p in args.site.rglob('*') if p.is_file() and p.suffix in {'.mjs', '.js', '.css', '.svg', '.gpx', '.csv', '.geojson', '.kml', '.zip'} and p.name != '_worker.js']
    def asset(path):
        url = origin + '/' + path.relative_to(args.site).as_posix()
        _, body = fetch(url, '*/*')
        if body != path.read_bytes():
            raise ValueError('Live asset differs from the validated artifact: ' + url)
    with ThreadPoolExecutor(max_workers=5) as pool:
        list(pool.map(asset, assets))
    if args.private_tools:
        for tool in ('gpx-viewer', 'google-timeline-inspector'):
            for suffix in ('', '/', '/index.html'):
                url = origin + '/tools/' + tool + suffix
                headers, body = fetch(url)
                if "connect-src 'none'" not in headers.get('Content-Security-Policy', ''):
                    raise ValueError('Missing private-file network boundary: ' + url)
                if headers.get('Referrer-Policy') != 'no-referrer' or b'/assets/acquisition.js' in body:
                    raise ValueError('Private-file tool privacy drift: ' + url)
    old_origins = [old.rstrip('/') for old in args.old_origin]
    def moved(pair):
        old, expected = pair
        status, location = redirect(old)
        if status != 301 or location not in expected:
            raise ValueError(f'Old URL {old} answered {status} {location or ""}, expected one 301 to a sitemap URL')
    pairs = [(old, {url}) for url in urls for old in old_urls(url, old_origins)]
    if old_origins:
        pairs += [(base + path, set(urls)) for base in [origin, *old_origins] for path in LEGACY_PATHS]
    with ThreadPoolExecutor(max_workers=5) as pool:
        list(pool.map(moved, pairs))
    summary = f'Verified {len(urls)} canonical HTML pages, matching sitemap and {len(assets)} exact public assets over HTTPS.'
    return summary + (f' {len(pairs)} old URLs answer one 301 to a sitemap URL.' if pairs else '')


if __name__ == '__main__':
    main()
