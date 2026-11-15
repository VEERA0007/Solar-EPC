// Builds the Solar EPC website from the Android app's own index.html.
// Run from the repository root: node web/build-web.mjs   (output: web/dist)
import { cpSync, readFileSync, writeFileSync, mkdirSync, rmSync } from 'node:fs';
import { resolve } from 'node:path';

const app = 'gensolar-android-project/gensolar-android/app';
const assets = resolve(app, 'src/main/assets');
const out = resolve('web/dist');
const gradle = readFileSync(resolve(app, 'build.gradle'), 'utf8');
const version = (gradle.match(/versionName\s+'([^']+)'/) || [])[1] || '';
const SDK = '10.12.5';

rmSync(out, { recursive: true, force: true });
mkdirSync(out, { recursive: true });
cpSync(assets, out, { recursive: true });
cpSync('web/firebase-config.js', resolve(out, 'firebase-config.js'));
cpSync('web/web-shim.js', resolve(out, 'web-shim.js'));
cpSync('web/manifest.webmanifest', resolve(out, 'manifest.webmanifest'));
let serviceWorker = readFileSync('web/sw.js', 'utf8');
serviceWorker = serviceWorker.replaceAll('__VERSION__', version || 'dev');
writeFileSync(resolve(out, 'sw.js'), serviceWorker);
cpSync('web/update-manager.js', resolve(out, 'update-manager.js'));

let html = readFileSync(resolve(out, 'index.html'), 'utf8');
const inject = [
  `<script>window.GENSOLAR_WEB_VERSION=${JSON.stringify(version)};</script>`,
  `<script src="https://www.gstatic.com/firebasejs/${SDK}/firebase-app-compat.js"></script>`,
  `<script src="https://www.gstatic.com/firebasejs/${SDK}/firebase-auth-compat.js"></script>`,
  `<script src="https://www.gstatic.com/firebasejs/${SDK}/firebase-firestore-compat.js"></script>`,
  `<script src="firebase-config.js"></script>`,
  `<script src="web-shim.js"></script>`,
].join('\n');
if (!html.includes('</body>')) throw new Error('index.html has no </body>');
html = html.replace('</body>', inject + '\n</body>');
// The Android-only "Update available" bar points at the APK. The website always serves the latest build.
html = html.replace('<title>Solar EPC</title>', '<title>Solar EPC</title>\n<link rel="icon" href="gensolar_app_icon.png">\n<link rel="manifest" href="manifest.webmanifest">\n<meta name="theme-color" content="#064e3b">\n<meta name="apple-mobile-web-app-capable" content="yes">\n<meta name="apple-mobile-web-app-status-bar-style" content="default">');
html = html.replace('</body>', '<script src="update-manager.js"></script>\n</body>');
writeFileSync(resolve(out, 'index.html'), html);
writeFileSync(resolve(out, '.nojekyll'), '');
console.log(`Built web/dist for version ${version}`);
