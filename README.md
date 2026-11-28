# Pod Charge

Pod Charge is a root-free Android battery monitor for compatible AirPods advertisements. It uses Bluetooth Low Energy on Android 12 and newer and stores battery readings on the phone. The [Android design](DESIGN.md) describes the UI, battery forecasting, and hardware validation.

## Build the app

Use JDK 17, Android SDK Platform 36, and Build Tools 35.0.0. Point `ANDROID_HOME` or `local.properties` at the SDK.

```sh
./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The app uses Compose Material 3. The battery dashboard can accept a replacement artwork composable, and the app theme owns its fallback colors and typography. The debug application ID is `dev.podcharge.debug` so it can run alongside the archived prototype.

## Signed APK in GitHub Actions

The [Android APK workflow](.github/workflows/android.yml) checks and builds the debug APK for pull requests and pushes to `main`. A manual run from the default branch can also sign and verify a release APK. Configure the GitHub repository secrets for the intended signing key before enabling that option.

| Secret | Value |
| --- | --- |
| `PODCHARGE_KEYSTORE_BASE64` | The binary keystore encoded with Base64 |
| `PODCHARGE_KEYSTORE_PASSWORD` | Keystore password |
| `PODCHARGE_KEY_ALIAS` | Alias of the signing key |
| `PODCHARGE_KEY_PASSWORD` | Signing key password |

From an authenticated `gh` session pointed at the repository, run `gh workflow run android.yml --ref main -f sign_release=true` to request the signed artifact. The workflow uploads the signed APK as `pod-charge-signed-release`. For local signing, set the three alias/password environment variables and run [`scripts/sign-apk.sh`](scripts/sign-apk.sh) with the unsigned APK, output APK, and keystore paths.

## Build and reload the archived prototype

The local debug build uses a JDK, Android SDK Platform 33, and Build Tools 33.0.0. Set `ANDROID_HOME` if the SDK is outside the default macOS location. The APK declares target API 36 and still needs release signing, a Play App Bundle, and compatibility testing before publication.

```sh
./archive/scripts/build.sh
adb -s emulator-5554 install -r --no-incremental archive/build/pod-charge.apk
adb -s emulator-5554 shell am start -n dev.podcharge/.MainActivity
```

Installation replaces the app in the running emulator and preserves its data and widgets. In the app, tap **Allow Bluetooth** to start scanning, then **Add home-screen widget** to pin the widget on supported launchers.

## Archived prototype readings and hardware verification

- Compatible, unencrypted Apple BLE advertisements provide battery values in 10% steps. These appear with a tilde. Unavailable readings appear as a dash. Support depends on AirPods model and firmware.
- Charging comes from the advertisement. An estimated time to full appears after observing at least 20 percentage points of progress over two minutes in a continuous charging session. The estimate uses the average rate so far and is rounded up to five minutes. The timestamp marks when the phone last received data.
- The emulator uses a virtual Bluetooth radio. Test the actual headset on a physical Android phone by granting Nearby devices, opening the case beside the phone, and checking that the dashboard and widget update as the earbuds or case change. Test alongside other nearby AirPods before claiming that device selection is reliable.
- Exact 1% readings require another protocol integration and compatibility testing. The public BLE advertisement path is root-free and approximate.
