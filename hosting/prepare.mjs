import { access, mkdir, writeFile } from 'node:fs/promises';

const directory = new URL('./public/.well-known/', import.meta.url);
const release = process.argv[2] === '--release';
const [argument = '', appleAppId = process.env.YOU2_APPLE_APP_ID, ...extra] =
  release ? [process.env.YOU2_ANDROID_SHA256] : process.argv.slice(2);
if (release && (process.argv.length !== 3 || !appleAppId || !/^[A-Za-z0-9_-]+$/.test(process.env.YOU2_RECAPTCHA_SITE_KEY ?? ''))) {
  console.error('Set YOU2_ANDROID_SHA256, YOU2_APPLE_APP_ID and YOU2_RECAPTCHA_SITE_KEY before preparing a release.');
  process.exit(1);
}
const iosOnly = !release && argument === '--ios';
const fingerprints = [...new Set(argument.split(',').map(value => value.toUpperCase()))];
const validAndroid = fingerprints.every(value => /^([A-F0-9]{2}:){31}[A-F0-9]{2}$/.test(value));
if (extra.length || (iosOnly ? !appleAppId : !validAndroid) ||
    (appleAppId !== undefined && !/^[A-Z0-9]{10}\.com\.alad1nks\.you2$/.test(appleAppId))) {
  console.error('Use --release with approved environment settings, or ANDROID_SHA256[,ANDROID_SHA256...]|--ios [APP_ID_PREFIX.com.alad1nks.you2]');
  process.exit(1);
}
await mkdir(directory, { recursive: true });
const androidFile = new URL('assetlinks.json', directory);
if (iosOnly) {
  await access(androidFile);
} else {
  await writeFile(androidFile, JSON.stringify([{
    relation: ['delegate_permission/common.handle_all_urls'],
    target: { namespace: 'android_app', package_name: 'com.alad1nks.you2', sha256_cert_fingerprints: fingerprints },
  }], null, 2) + '\n');
}
// An empty association list explicitly leaves iOS unsupported until an Apple app ID
// is supplied; do not publish a fake team ID or claim Universal Links work without it.
await writeFile(new URL('apple-app-site-association', directory), JSON.stringify({
  applinks: { apps: [], details: appleAppId ? [{ appID: appleAppId, paths: ['/nfc/*'] }] : [] },
}, null, 2) + '\n');
console.log(`Prepared Android links; iOS links ${appleAppId ? 'configured' : 'not configured'}.`);
