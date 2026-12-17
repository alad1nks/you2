import { mkdir, writeFile } from 'node:fs/promises';

const [android = '', appleAppId, ...extra] = process.argv.slice(2);
const fingerprints = [...new Set(android.split(',').map(value => value.toUpperCase()))];
if (extra.length || !fingerprints.every(value => /^([A-F0-9]{2}:){31}[A-F0-9]{2}$/.test(value)) ||
    (appleAppId !== undefined && !/^[A-Z0-9]{10}\.com\.alad1nks\.you2$/.test(appleAppId))) {
  console.error('Usage: node hosting/prepare.mjs ANDROID_SHA256[,ANDROID_SHA256...] [APPLE_APP_ID_PREFIX.com.alad1nks.you2]');
  process.exit(1);
}
const directory = new URL('./public/.well-known/', import.meta.url);
await mkdir(directory, { recursive: true });
await writeFile(new URL('assetlinks.json', directory), JSON.stringify([{
  relation: ['delegate_permission/common.handle_all_urls'],
  target: { namespace: 'android_app', package_name: 'com.alad1nks.you2', sha256_cert_fingerprints: fingerprints },
}], null, 2) + '\n');
// An empty association list explicitly leaves iOS unsupported until an Apple app ID
// is supplied; do not publish a fake team ID or claim Universal Links work without it.
await writeFile(new URL('apple-app-site-association', directory), JSON.stringify({
  applinks: { apps: [], details: appleAppId ? [{ appID: appleAppId, paths: ['/nfc/*'] }] : [] },
}, null, 2) + '\n');
console.log(`Prepared Android links; iOS links ${appleAppId ? 'configured' : 'not configured'}.`);
