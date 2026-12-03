// Checks the built Pages handler against the built sitemap: every old-host or
// alias form of a sitemap URL, and every legacy URL, must 301 straight to a
// sitemap URL. scripts/check_live_urls.py checks the same on the deployed site.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';

const publicDir = new URL('../public/', import.meta.url);
const source = await readFile(new URL('_worker.js', publicDir), 'utf8');
const worker = (await import(`data:text/javascript;base64,${Buffer.from(source).toString('base64')}`)).default;
const sitemap = [...(await readFile(new URL('sitemap.xml', publicDir), 'utf8')).matchAll(/<loc>([^<]+)<\/loc>/g)]
  .map(match => match[1]);
const listed = new Set(sitemap);

async function redirect(url) {
  const response = await worker.fetch(new Request(url), {});
  return { status: response.status, location: response.headers.get('Location') };
}

function aliases(path) {
  if (path === '/') return ['/', '/index.html'];
  if (path.endsWith('/')) return [path, path.slice(0, -1), `${path}index.html`];
  return [path, `${path}.html`, `${path}/`];
}

test('sitemap lists final whereday.com URLs only', () => {
  assert.ok(sitemap.length > 50);
  for (const url of sitemap) {
    assert.match(url, /^https:\/\/whereday\.com\//);
    assert.doesNotMatch(url, /\.html$|[?#]/, url);
  }
});

test('every old-host and alias form of a sitemap URL redirects in one hop', async () => {
  for (const url of sitemap) {
    const { pathname } = new URL(url);
    for (const host of ['isome.isolated.tech', 'www.whereday.com']) {
      for (const alias of aliases(pathname)) {
        assert.deepEqual(await redirect(`https://${host}${alias}`), { status: 301, location: url }, host + alias);
      }
    }
  }
});

test('legacy URLs redirect to a sitemap page', async () => {
  for (const path of ['/gpx/1.0', '/gpx/', '/samples/synthetic-extension']) {
    for (const host of ['isome.isolated.tech', 'whereday.com']) {
      const { status, location } = await redirect(`https://${host}${path}`);
      assert.equal(status, 301, host + path);
      assert.ok(listed.has(location), `${host}${path} -> ${location} is not in the sitemap`);
    }
  }
});
