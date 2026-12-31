import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { copyFile, cp, mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

const source = new URL('../', import.meta.url);

// Test data stays in a disposable tree. Never replace a developer's associations or staged app.
async function fixture(t) {
  const cwd = await mkdtemp(join(tmpdir(), 'you2-hosting-test-'));
  t.after(() => rm(cwd, { recursive: true, force: true }));
  const publicDir = join(cwd, 'hosting/public');
  const web = join(publicDir, 'app');
  const dist = join(cwd, 'webApp/build/dist/js/productionExecutable');
  await mkdir(publicDir, { recursive: true });
  await mkdir(dist, { recursive: true });
  for (const file of ['firebase.json', 'hosting/prepare.mjs', 'hosting/verify.mjs', 'hosting/test.mjs',
    'hosting/public/index.html', 'hosting/public/pairing.js']) {
    await copyFile(new URL(file, source), join(cwd, file));
  }
  const env = {
    ...process.env,
    YOU2_ANDROID_SHA256: Array(32).fill('AA').join(':'),
    YOU2_APPLE_APP_ID: 'TEST123456.com.alad1nks.you2',
    YOU2_RECAPTCHA_SITE_KEY: 'test-key',
  };
  const run = (args, extra = {}) => execFileSync(process.execPath, args, {
    cwd, env: { ...env, ...extra }, stdio: 'pipe', timeout: 60000,
  });
  await writeFile(join(dist, 'index.html'), '<meta name="you2-recaptcha" content="test-key"><script src="webApp.js"></script>');
  for (const file of ['webApp.js', 'app-locale.js', 'styles.css', 'skiko.wasm', 'chunk.wasm']) {
    await writeFile(join(dist, file), 'fixture');
  }
  await cp(dist, web, { recursive: true });
  await writeFile(join(dist, 'webApp.js.map'), 'not for deployment');
  run(['hosting/prepare.mjs', '--release']);
  return { cwd, web, publicDir, run };
}

test('predeploy requires all approved inputs and the current distribution without maps', async t => {
  const { cwd, web, publicDir, run } = await fixture(t);
  const config = JSON.parse(await readFile(join(cwd, 'firebase.json'), 'utf8'));
  assert.deepEqual(config.hosting.predeploy, ['node hosting/verify.mjs --pairing --release']);
  const verify = extra => run(['hosting/verify.mjs', '--pairing', '--release'], extra);
  verify();
  for (const key of ['YOU2_ANDROID_SHA256', 'YOU2_APPLE_APP_ID', 'YOU2_RECAPTCHA_SITE_KEY']) {
    assert.throws(() => run(['hosting/prepare.mjs', '--release'], { [key]: undefined }));
    assert.throws(() => verify({ [key]: undefined }));
    assert.throws(() => verify({ [key]: 'mismatch' }));
  }
  verify();
  const links = join(publicDir, '.well-known/assetlinks.json');
  const original = await readFile(links);
  const parsed = JSON.parse(original);
  parsed[0].target.sha256_cert_fingerprints.push(Array(32).fill('BB').join(':'));
  await writeFile(links, JSON.stringify(parsed));
  assert.throws(() => verify());
  await writeFile(links, original);
  for (const file of [join(web, 'webApp.js.map'), join(publicDir, 'unexpected.txt')]) {
    await writeFile(file, 'unexpected');
    assert.throws(() => verify());
    await rm(file);
  }
  await writeFile(join(web, 'webApp.js'), 'stale');
  assert.throws(() => verify());
  await writeFile(join(web, 'webApp.js'), 'fixture');
  verify();
  await rm(join(web, 'chunk.wasm'));
  assert.throws(() => verify());
});

test('demo Hosting serves the fallback, both associations and the complete Web entry point', async t => {
  const { run } = await fixture(t);
  const cli = fileURLToPath(new URL('firebase-tests/node_modules/firebase-tools/lib/bin/firebase.js', source));
  run([cli, 'emulators:exec', '--project', 'demo-you2', '--only', 'hosting', 'node hosting/test.mjs --pairing']);
});
