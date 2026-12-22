import assert from 'node:assert/strict';
import { access, readFile } from 'node:fs/promises';

try {
  const directory = new URL('./public/.well-known/', import.meta.url);
  const links = JSON.parse(await readFile(new URL('assetlinks.json', directory), 'utf8'));
  assert(links.length > 0);
  for (const link of links) {
    assert(link.relation.includes('delegate_permission/common.handle_all_urls'));
    assert.equal(link.target.package_name, 'com.alad1nks.you2');
    assert(link.target.sha256_cert_fingerprints.length > 0);
    assert(link.target.sha256_cert_fingerprints.every(value => /^([A-F0-9]{2}:){31}[A-F0-9]{2}$/.test(value)));
  }
  const apple = JSON.parse(await readFile(new URL('apple-app-site-association', directory), 'utf8'));
  assert(Array.isArray(apple.applinks.details));
  if (process.argv.includes('--pairing')) {
    assert(apple.applinks.details.length > 0, 'Missing iOS association');
    const html = await readFile(new URL('./public/app/index.html', import.meta.url), 'utf8');
    assert.match(html, /name="you2-recaptcha" content="[A-Za-z0-9_-]+"/);
    await access(new URL('./public/app/webApp.js', import.meta.url));
  }
  for (const app of apple.applinks.details) {
    assert(/^[A-Z0-9]{10}\.com\.alad1nks\.you2$/.test(app.appID));
    assert.deepEqual(app.paths, ['/nfc/*']);
  }
  console.log('Hosting associations validated.');
} catch {
  console.error('Check hosting/prepare.mjs inputs. For --pairing supply an Apple app ID and run :webApp:stagePairingWeb.');
  process.exit(1);
}
