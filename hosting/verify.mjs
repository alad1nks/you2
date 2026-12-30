import { readdir, readFile, stat } from 'node:fs/promises';
import { join, relative } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('./public/', import.meta.url));
const distribution = fileURLToPath(new URL('../webApp/build/dist/js/productionExecutable/', import.meta.url));
const release = process.argv.includes('--release');
const pairing = release || process.argv.includes('--pairing');

function check(ok, message) {
  if (!ok) throw new Error(message);
}

async function files(directory) {
  const entries = await readdir(directory, { recursive: true, withFileTypes: true });
  check(entries.every(e => e.isFile() || e.isDirectory()), 'Unexpected link in Hosting build.');
  return entries.filter(e => e.isFile()).map(e => relative(directory, join(e.parentPath, e.name))).sort();
}

async function verifyWeb() {
  const app = join(root, 'app');
  const html = await readFile(join(app, 'index.html'), 'utf8');
  const key = html.match(/name="you2-recaptcha" content="([A-Za-z0-9_-]+)"/)?.[1];
  check(key && html.includes('src="webApp.js"'), 'Missing Web entry point or reCAPTCHA key.');
  for (const name of ['webApp.js', 'app-locale.js', 'styles.css', 'skiko.wasm']) {
    const info = await stat(join(app, name));
    check(info.isFile() && info.size > 0, 'Empty Web asset: ' + name);
  }
  if (!release) return;
  check(key === process.env.YOU2_RECAPTCHA_SITE_KEY, 'Web build does not match YOU2_RECAPTCHA_SITE_KEY.');
  const expected = (await files(distribution)).filter(name => !name.endsWith('.map'));
  const actual = await files(root);
  const allowed = [
    'index.html', 'pairing.js', join('.well-known', 'assetlinks.json'),
    join('.well-known', 'apple-app-site-association'), ...expected.map(name => join('app', name)),
  ].sort();
  check(actual.length === allowed.length && actual.every((name, i) => name === allowed[i]),
    'Hosting contains missing or extra files. Review hosting/public and restage the Web build.');
  for (const name of expected) {
    const built = await readFile(join(distribution, name));
    check(built.equals(await readFile(join(app, name))), 'Stale Web assets. Run :webApp:stagePairingWeb.');
  }
}

try {
  check(process.argv.slice(2).every(arg => ['--pairing', '--release'].includes(arg)), 'Unknown verification option.');
  const directory = join(root, '.well-known');
  const links = JSON.parse(await readFile(join(directory, 'assetlinks.json'), 'utf8'));
  check(Array.isArray(links) && links.length > 0, 'Missing Android association.');
  for (const link of links) {
    check(Array.isArray(link.relation) && link.relation.includes('delegate_permission/common.handle_all_urls') &&
      link.target?.namespace === 'android_app' && link.target.package_name === 'com.alad1nks.you2',
    'Invalid Android association.');
    const fingerprints = link.target.sha256_cert_fingerprints;
    check(Array.isArray(fingerprints) && fingerprints.length > 0 &&
      fingerprints.every(value => typeof value === 'string' && /^([A-F0-9]{2}:){31}[A-F0-9]{2}$/.test(value)),
    'Invalid Android signing fingerprints.');
  }
  const apple = JSON.parse(await readFile(join(directory, 'apple-app-site-association'), 'utf8'));
  const details = apple.applinks?.details;
  check(Array.isArray(details) && (!pairing || details.length > 0), 'Missing iOS association.');
  for (const app of details) {
    check(/^[A-Z0-9]{10}\.com\.alad1nks\.you2$/.test(app.appID) &&
      Array.isArray(app.paths) && app.paths.length === 1 && app.paths[0] === '/nfc/*', 'Invalid iOS association.');
  }
  if (release) {
    const approved = process.env.YOU2_ANDROID_SHA256?.toUpperCase().split(',');
    const actual = links.flatMap(link => link.target.sha256_cert_fingerprints);
    check(approved && actual.length === approved.length && new Set(actual).size === actual.length &&
      actual.every(value => approved.includes(value)), 'Check YOU2_ANDROID_SHA256 against release certificates only.');
    check(details.length === 1 && details[0].appID === process.env.YOU2_APPLE_APP_ID,
      'Check YOU2_APPLE_APP_ID against the signed application identifier.');
  }
  if (pairing) await verifyWeb();
  console.log(pairing ? 'Hosting pairing build validated.' : 'Hosting associations validated.');
} catch (error) {
  // Never echo the contents of malformed configuration files.
  console.error(error.constructor === Error && !error.code ? error.message : 'Missing or malformed Hosting files.');
  console.error('Check hosting/prepare.mjs inputs and run :webApp:stagePairingWeb before publishing.');
  process.exitCode = 1;
}
