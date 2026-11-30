# فاستبقوا الخيرات

Islamic challenges between friends (Android app, Capacitor 7).

## Build on GitHub
1. Upload all the files of this folder to the root of the repository (package.json, capacitor.config.json, www/, native/, scripts/, keystore/, README.md, database.rules.json).
2. Create `.github/workflows/build.yml` with the content given separately.
3. Open the Actions tab, wait for the green check, then download the APK from "Artifacts".

## Important files: never delete them
- `keystore/debug.keystore`: the app's signing key. Every build must use it, otherwise Android refuses to install updates.
  SHA-256 must start with `95:2F:33:7C` (printed at the end of each build).
- `native/` + `scripts/android-setup.js`: 3 home-screen widgets (يومي، تقدّمي، ترتيبي), app icon and splash screen, added automatically after `npx cap sync android`.
- The version number goes up automatically with every GitHub build (1.0.1, 1.0.2…), so each new APK installs as an update.

## Update the app
Replace only `www/index.html` on GitHub. The build starts automatically.

## Backend
Firebase project `fastabiqu1` (free Spark plan, no card).
- Authentication: Anonymous sign-in enabled.
- Realtime Database (europe-west1): rules = `database.rules.json`.
