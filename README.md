# Pod Charge

Pod Charge is a root-free Android battery monitor for compatible AirPods on Android 12 and newer.

The app listens for Bluetooth battery reports from nearby AirPods and shows the left earbud, right earbud, and case in the dashboard and home-screen widget. A lightning icon indicates charging, and a timestamp tells you when the last report arrived. Readings become stale when fresh reports stop arriving.

Compatible reports provide battery levels in 10% steps. For supported models with a verified reporting format, a Kalman filter learns how quickly each battery charges or drains. As enough reliable readings arrive, it can estimate a percentage between those steps and the time to full or empty. Estimates are labeled separately from reported levels and hidden when confidence is too low. An estimated percentage is not a measured 1% reading. Processing and storage happen on the Android phone.

## Build the app

Use JDK 17, Android SDK Platform 36, and Build Tools 35.0.0. Point `ANDROID_HOME` or `local.properties` at the SDK.

```sh
./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The app uses Compose Material 3. The battery dashboard can accept a replacement artwork composable, and the app theme owns its fallback colors and typography. The debug application ID is `dev.podcharge.debug`.

## Signed APK in GitHub Actions

The [Android APK workflow](.github/workflows/android.yml) checks and builds the debug APK for pull requests and pushes to `main`. A manual run from the default branch can sign and verify a release APK, then create a GitHub Release named for the app version. Update `versionName` before publishing another release. The signing key is stored in `.signing/` locally and in repository Actions secrets.

| Secret | Value |
| --- | --- |
| `PODCHARGE_KEYSTORE_BASE64` | The binary keystore encoded with Base64 |
| `PODCHARGE_KEYSTORE_PASSWORD` | Keystore password |
| `PODCHARGE_KEY_ALIAS` | Alias of the signing key |
| `PODCHARGE_KEY_PASSWORD` | Signing key password |

From an authenticated `gh` session pointed at the repository, run `gh workflow run android.yml --ref main -f sign_release=true` to publish the signed APK. The workflow uploads it as an artifact and attaches it to a GitHub Release. For local signing, set the three alias/password environment variables and run [`scripts/sign-apk.sh`](scripts/sign-apk.sh) with the unsigned APK, output APK, and keystore paths.

## Bluetooth readings and hardware verification

- Compatible, unencrypted Apple BLE advertisements provide battery values in 10% steps. These appear with a tilde. Unavailable readings appear as a dash. Support depends on AirPods model and firmware.
- Charging comes from the advertisement. Forecasts require sufficient history and confidence in the charge or discharge rate. Changing charging state resets the filter, and stale readings lose their estimates. Time-to-full forecasts are suppressed near full charge, where charging slows down.
- The emulator uses a virtual Bluetooth radio. Test the actual headset on a physical Android phone by granting Nearby devices, opening the case beside the phone, and checking that the dashboard and widget update as the earbuds or case change. Test alongside other nearby AirPods before claiming that device selection is reliable.
- Exact 1% readings require another protocol integration and compatibility testing. The public BLE advertisement path is root-free and approximate.
