import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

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
  for (const app of apple.applinks.details) {
    assert(/^[A-Z0-9]{10}\.com\.alad1nks\.you2$/.test(app.appID));
    assert.deepEqual(app.paths, ['/nfc/*']);
  }
  console.log('Hosting associations validated.');
} catch {
  console.error('Hosting associations missing or invalid. Run node hosting/prepare.mjs with the signing certificate SHA-256 first.');
  process.exit(1);
}
