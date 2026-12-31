import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { copyFile, mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { runInNewContext } from 'node:vm';

const script = await readFile(new URL('public/pairing.js', import.meta.url), 'utf8');
const path = '/nfc/' + 'a'.repeat(43);

async function fallback(pathname, search = '', hash = '', available = true, scriptType = 'text/javascript') {
  const requests = [];
  const button = { hidden: true };
  let target;
  runInNewContext(script, {
    location: { pathname, search, hash, replace: value => { target = value; } },
    document: { getElementById: () => button },
    fetch: async (url, options) => {
      requests.push([url, options.method]);
      return { ok: available, headers: new Headers({ 'content-type': url.endsWith('.js') ? scriptType : 'text/html' }) };
    },
  });
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(target, undefined);
  if (!button.hidden) button.onclick();
  return { target, requests };
}

test('fallback forwards only a valid link in a fragment after a click', async () => {
  const { target, requests } = await fallback(path);
  assert.equal(target, '/app/#' + path.slice(1));
  assert.deepEqual(requests, [['/app/index.html', 'HEAD'], ['/app/webApp.js', 'HEAD']]);
  for (const args of [[path + '/'], [path, '?x'], [path, '', '#x'], ['/'], [path.slice(1)], [path.slice(0, -1)]]) {
    assert.deepEqual(await fallback(...args), { target: undefined, requests: [] });
  }
  assert.equal((await fallback(path, '', '', false)).target, undefined);
  assert.equal((await fallback(path, '', '', true, 'text/html')).target, undefined);
});

test('iOS setup leaves all existing Android certificates intact', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'you2-hosting-'));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const file = join(directory, 'prepare.mjs');
  await copyFile(new URL('prepare.mjs', import.meta.url), file);
  const run = (...args) => execFileSync(process.execPath, [file, ...args], {
    env: { ...process.env, YOU2_APPLE_APP_ID: undefined }, stdio: 'pipe',
  });
  const android = join(directory, 'public/.well-known/assetlinks.json');
  const apple = join(directory, 'public/.well-known/apple-app-site-association');
  run(['AA', 'BB'].map(byte => Array(32).fill(byte).join(':')).join(','));
  const verifyFile = join(directory, 'verify.mjs');
  await copyFile(new URL('verify.mjs', import.meta.url), verifyFile);
  const verify = () => execFileSync(process.execPath, [verifyFile, '--pairing'], { stdio: 'pipe' });
  const web = join(directory, 'public/app');
  await mkdir(web);
  await writeFile(join(web, 'index.html'), '<meta name="you2-recaptcha" content="test-key"><script src="webApp.js"></script>');
  for (const asset of ['webApp.js', 'app-locale.js', 'styles.css', 'skiko.wasm']) {
    await writeFile(join(web, asset), 'fixture');
  }
  assert.throws(verify);
  const before = await readFile(android, 'utf8');
  const appID = 'TEST123456.com.alad1nks.you2';
  run('--ios', appID);
  verify();
  await writeFile(join(web, 'webApp.js'), '');
  assert.throws(verify);
  await writeFile(join(web, 'webApp.js'), 'fixture');
  await writeFile(join(web, 'index.html'), '<meta name="you2-recaptcha" content="">');
  assert.throws(verify);
  assert.throws(() => run('--ios', 'invalid'));
  assert.equal(await readFile(android, 'utf8'), before);
  assert.deepEqual(JSON.parse(await readFile(apple, 'utf8')).applinks.details, [{ appID, paths: ['/nfc/*'] }]);
});
