import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { readFile, readdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';

const live = process.argv.includes('--live');
const pairing = live || process.argv.includes('--pairing');
const base = live ? 'https://you2-ae09a.web.app' : 'http://127.0.0.1:5000';
const root = new URL('./public/', import.meta.url);

async function request(path, mime, method = 'GET') {
  const response = await fetch(base + path, { method, redirect: 'error', signal: AbortSignal.timeout(30000) });
  assert.equal(response.status, 200, method + ' ' + path);
  assert.match(response.headers.get('content-type'), mime, path);
  return response;
}

async function compare(path, mime, file = path) {
  const response = await request(path, mime);
  assert.match(response.headers.get('cache-control'), /no-cache/, path);
  const local = await readFile(new URL(file.slice(1), root));
  assert(local.equals(Buffer.from(await response.arrayBuffer())), 'Unexpected Hosting content at ' + path);
}

for (const name of ['assetlinks.json', 'apple-app-site-association']) {
  const path = '.well-known/' + name;
  const response = await request('/' + path, /^application\/json\b/i);
  assert.deepEqual(await response.json(), JSON.parse(await readFile(new URL(path, root), 'utf8')));
}
const token = 'a'.repeat(43);
const page = await request('/nfc/' + token, /^text\/html\b/i);
assert.equal(page.headers.get('x-content-type-options'), 'nosniff');
assert.equal(page.headers.get('referrer-policy'), 'no-referrer');
assert.match(page.headers.get('cache-control'), /no-store/);
const html = await page.text();
assert(!html.includes(token));
assert(html === await readFile(new URL('index.html', root), 'utf8'), 'Published NFC page differs from this checkout.');
assert.match(html, /Установите you2.*Android.*iOS.*Ссылок на Google Play и App Store пока нет/s);
assert.match(html, /После установки.*снова приложите телефон к брелку.*вторым брелком/s);
assert.match(html, /default-src 'none'/);
assert.doesNotMatch(html, /<(form|a)\b|https?:\/\//i);
assert.match(html, /<script src="\/pairing.js"><\/script>/);
assert.match(html, /script-src 'self'; connect-src 'self'/);
assert.match(html, /<button id="web"[^>]*hidden/);
const javascript = /^(application|text)\/(x-)?javascript\b/i;
await compare('/pairing.js', javascript);

const verify = fileURLToPath(new URL('verify.mjs', import.meta.url));
execFileSync(process.execPath, [verify, ...(pairing ? ['--pairing'] : [])], { stdio: 'inherit' });
if (pairing) {
  const type = /^text\/html\b/i;
  await request('/app/index.html', type, 'HEAD');
  await request('/app/webApp.js', javascript, 'HEAD');
  await compare('/app/', type, '/app/index.html');
  await compare('/app/index.html', type);
  await compare('/app/styles.css', /^text\/css\b/i);
  await compare('/app/app-locale.js', javascript);
  await compare('/app/webApp.js', javascript);
  for (const name of await readdir(new URL('app/', root))) {
    if (name.endsWith('.wasm')) await compare('/app/' + name, /^application\/wasm\b/i);
  }
}
console.log('Hosting URL routing, associations, headers and requested assets passed.');
