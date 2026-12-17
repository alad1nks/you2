import assert from 'node:assert/strict';

import { readFile } from 'node:fs/promises';

const live = process.argv.includes('--live');
const base = live ? 'https://you2-ae09a.web.app' : 'http://127.0.0.1:5000';
const links = await fetch(`${base}/.well-known/assetlinks.json`, { redirect: 'error' });
assert.equal(links.status, 200);
assert.match(links.headers.get('content-type'), /application\/json/);
const associations = await links.json();
assert.equal(associations[0].target.package_name, 'com.alad1nks.you2');
if (live) {
  const expected = new URL('./public/.well-known/assetlinks.json', import.meta.url);
  assert.deepEqual(associations, JSON.parse(await readFile(expected, 'utf8')));
}
const apple = await fetch(`${base}/.well-known/apple-app-site-association`, { redirect: 'error' });
assert.equal(apple.status, 200);
assert.match(apple.headers.get('content-type'), /application\/json/);
const aasa = await apple.json();
assert(Array.isArray(aasa.applinks.details));
if (live) {
  const expected = new URL('./public/.well-known/apple-app-site-association', import.meta.url);
  assert.deepEqual(aasa, JSON.parse(await readFile(expected, 'utf8')));
}
const token = 'a'.repeat(43);
const page = await fetch(`${base}/nfc/${token}`);
assert.equal(page.status, 200);
assert.equal(page.headers.get('referrer-policy'), 'no-referrer');
assert.match(page.headers.get('cache-control'), /no-store/);
const html = await page.text();
assert(html.includes('you2'));
assert(!html.includes(token));
console.log('Hosting URL routing, associations and headers passed.');
