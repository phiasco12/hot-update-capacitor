# Hot Update Capacitor Android 1.0.2 (development)
One package targeting Capacitor 6, 7 and 8. Native compilation/device tests remain outstanding for each version. Reporting/enrollment not implemented. Uses Java 17 language level and inherits the host Android SDK settings. Use the host Capacitor version's required JDK (17 for 6, 21 for 7/8). Android only.

1. Preserve the embedded public key; if not installed, run `python3 prepare.py`. Upload this separate plugin repository to GitHub.
2. Install with `npm install https://github.com/phiasco12/hot-update-capacitor.git`. In normal projects run `npx cap sync android` and `node node_modules/hot-update-capacitor/configure-android.cjs`. This changes the generated Java MainActivity superclass only. Custom/Kotlin activities require manual integration. Do not use other live update providers or remote server.url.
3. In Monaca, keep the existing Capacitor dependencies. Append ` && node node_modules/hot-update-capacitor/configure-android.cjs` to the existing monaca:trapeze-android script in package.json. This assumes Monaca runs this script after generating Android files, before compiling; verify the startup configured message in the build log.
4. Merge `"plugins": { "HotUpdate": { "appKey": "YOUR_DASHBOARD_KEY" } }` into capacitor.config.json. Register the actual app ID and Android versionName in the existing dashboard.
5. In a plain HTML/JS app use `window.Capacitor.Plugins.HotUpdate.checkAndApply({endpoint: 'https://api.hotupdate.workers.dev/hot_update_app/public/check.php'})` after Capacitor is available; bundled apps may import HotUpdate from hot-update-capacitor. Check getInfo(), publish one existing bundled file, accept the native popup, fully terminate the process and reopen. Verify activeSequence, the actual changed file, offline and manual rollback. No automatic restart.

No Cloudflare or Cordova changes required. Do not use in production until native tests pass.
