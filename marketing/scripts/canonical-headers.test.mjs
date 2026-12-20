import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';

const source = (await readFile(new URL('../worker.js', import.meta.url), 'utf8'))
  .replace('__PAGE_MARKDOWN__', JSON.stringify({ '/about': '/_markdown/about.md', '/blog/x/': '/_markdown/blog/x/index.md' }));
const worker = (await import(`data:text/javascript;base64,${Buffer.from(source).toString('base64')}`)).default;
const env = { ASSETS: { fetch: async () => new Response('# Page', { headers: { 'Content-Type': 'text/markdown' } }) } };
const fetchPage = (url, headers = {}) => worker.fetch(new Request(url, { headers }), env);

test('raw Markdown copies point to their HTML page as canonical', async () => {
  const about = await fetchPage('https://whereday.com/_markdown/about.md');
  assert.equal(about.headers.get('Link'), '<https://whereday.com/about>; rel="canonical"');
  const guide = await fetchPage('https://whereday.com/_markdown/blog/x/index.md');
  assert.equal(guide.headers.get('Link'), '<https://whereday.com/blog/x/>; rel="canonical"');
});

test('negotiated Markdown names the production host as canonical on any host', async () => {
  const response = await fetchPage('https://preview.spotted.pages.dev/blog/x/', { Accept: 'text/markdown' });
  assert.match(response.headers.get('Link'), /^<https:\/\/whereday\.com\/blog\/x\/>; rel="canonical"/);
  assert.doesNotMatch(response.headers.get('Link'), /pages\.dev/);
});

test('alternate hosts redirect permanently to the canonical host', async () => {
  for (const url of ['https://www.whereday.com/about?ref=x', 'http://isome.isolated.tech/blog/x/']) {
    const response = await fetchPage(url);
    assert.equal(response.status, 301);
    assert.match(response.headers.get('Location'), /^https:\/\/whereday\.com\//);
  }
});

test('other assets do not get a canonical header', async () => {
  const response = await fetchPage('https://whereday.com/samples/travel-journal-template.md');
  assert.equal(response.headers.get('Link'), null);
});
