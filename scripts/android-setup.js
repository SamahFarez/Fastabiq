// Runs automatically after "npx cap sync android" (Capacitor hook in package.json).
// 1) copies native code (home-screen widgets) and resources (icon, splash) into the Android project
// 2) registers the widgets in AndroidManifest.xml
// 3) signs every build with the same key (keystore/debug.keystore) so updates install over the old app
const fs = require('fs');
const path = require('path');

if (process.env.CAPACITOR_PLATFORM_NAME && process.env.CAPACITOR_PLATFORM_NAME !== 'android') process.exit(0);
const root = process.cwd();
const app = path.join(root, 'android', 'app');
const main = path.join(app, 'src', 'main');
if (!fs.existsSync(main)) { console.log('[setup] android project not found, skipping'); process.exit(0); }

function copyDir(src, dst) {
  fs.mkdirSync(dst, { recursive: true });
  for (const f of fs.readdirSync(src)) {
    const s = path.join(src, f), d = path.join(dst, f);
    if (fs.statSync(s).isDirectory()) copyDir(s, d); else fs.copyFileSync(s, d);
  }
}
copyDir(path.join(root, 'native', 'android', 'java'), path.join(main, 'java'));
copyDir(path.join(root, 'native', 'android', 'res'), path.join(main, 'res'));

const manifestPath = path.join(main, 'AndroidManifest.xml');
let m = fs.readFileSync(manifestPath, 'utf8');
const widgets = [['TodayWidget', 'يومي', 'widget_today_info'], ['SmallWidget', 'تقدّمي', 'widget_small_info'], ['RankWidget', 'ترتيبي', 'widget_rank_info'], ['OccasionWidget', 'المناسبة القادمة', 'widget_occasion_info'], ['MoonWidget', 'القمر الليلة', 'widget_moon_info']];
let add = '';
for (const [cls, label, info] of widgets) {
  if (m.includes('com.fastabiqu.app.' + cls + '"')) continue;
  add += `
        <receiver android:name="com.fastabiqu.app.${cls}" android:exported="false" android:label="${label}">
            <intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE" /></intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/${info}" />
        </receiver>`;
}
if (add) { m = m.replace('</application>', add + '\n    </application>'); fs.writeFileSync(manifestPath, m); }

const gradlePath = path.join(app, 'build.gradle');
let g = fs.readFileSync(gradlePath, 'utf8');
// version goes up with every GitHub build, so Android always sees a newer version
if (!g.includes('GITHUB_RUN_NUMBER')) {
  g = g.replace(/versionCode\s+\d+/, 'versionCode Integer.parseInt(System.getenv("GITHUB_RUN_NUMBER") ?: "1")')
       .replace(/versionName\s+"[^"]*"/, 'versionName "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")');
  fs.writeFileSync(gradlePath, g);
}
if (!g.includes('fixedKey')) {
  g += `

// Same signing key for every build (added by scripts/android-setup.js)
android {
    signingConfigs {
        fixedKey {
            storeFile file("../../keystore/debug.keystore")
            storePassword "android"
            keyAlias "androiddebugkey"
            keyPassword "android"
        }
    }
    buildTypes {
        debug { signingConfig signingConfigs.fixedKey }
        release { signingConfig signingConfigs.fixedKey }
    }
}
`;
  fs.writeFileSync(gradlePath, g);
}
g = fs.readFileSync(gradlePath, 'utf8');
if (!g.includes('androidx.work:work-runtime')) {
  g += `
// Background check for friend reminders and invitations (added by scripts/android-setup.js)
dependencies {
    implementation "androidx.work:work-runtime:2.9.1"
}
`;
  fs.writeFileSync(gradlePath, g);
}

// Google sign-in plugin pulls androidx.browser 1.9.0, which needs compileSdk 36 / AGP 8.9.
// Pin it to 1.8.0 (works with Capacitor 7: compileSdk 35, AGP 8.7).
const rootGradle = path.join(root, 'android', 'build.gradle');
let rg = fs.readFileSync(rootGradle, 'utf8');
if (!rg.includes('androidx.browser:browser:1.8.0')) {
  rg += `
// added by scripts/android-setup.js
allprojects {
    configurations.all {
        resolutionStrategy {
            force 'androidx.browser:browser:1.8.0'
        }
    }
}
`;
  fs.writeFileSync(rootGradle, rg);
}
console.log('[setup] widgets, icon, splash, version and signing key added');
