# Pod Charge

Pod Charge is a root-free Android battery monitor for compatible AirPods on Android 12 and newer.

The app listens for Bluetooth battery reports from nearby AirPods and shows the left earbud, right earbud, and case in the dashboard and home-screen widget. A lightning icon indicates charging, and a timestamp tells you when the last report arrived. Readings become stale when fresh reports stop arriving.

Compatible reports provide battery levels in 10% steps. For supported models with a verified reporting format, a Kalman filter learns how quickly each battery charges or drains. As enough reliable readings arrive, it can estimate a percentage between those steps and the time to full or empty. Estimates are labeled separately from reported levels and hidden when confidence is too low. An estimated percentage is not a measured 1% reading. Processing and storage happen on the Android phone.

## Get started

Download the APK from [Releases](https://github.com/envp/airpods-battery-monitor/releases/latest), install it, and allow Nearby devices when prompted. Turn on Bluetooth and open the AirPods case near your phone. Use **Add home screen widget** to keep battery readings on your home screen.

Compatibility depends on the AirPods model, firmware, and Android phone. Physical device validation is still in progress.

If detection stays on **Searching nearby**, keep the case open beside the phone for 30 seconds, then open **More → Diagnostics → Share attachment**. Choose your email app to send the text report with your AirPods generation and a description of the problem. You can review the report before sharing it.

## Build from source

Use JDK 17, Android SDK Platform 36, and Build Tools 35.0.0. Point `ANDROID_HOME` or `local.properties` at the SDK.

```sh
./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The [build workflow](.github/workflows/android.yml) runs lint, unit tests, and APK assembly for pull requests and pushes to `main`.

For testing with real AirPods advertisements on macOS, see the [Bluetooth emulator dev tools](scripts/dev-bluetooth/README.md).

Continuity message parsing incorporates logic from [PodDeck](https://github.com/juanmmm21/PodDeck), with its [MIT license notice](app/src/main/res/raw/poddeck_license.txt) included in the app.
