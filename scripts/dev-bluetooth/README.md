# Bluetooth emulator dev tools

Capture live AirPods advertisements on a Mac and relay their manufacturer bytes into an Android emulator's virtual Bluetooth radio. The app receives them through its regular Android scan and decoder. No changes to the APK are needed.

This checks real packet decoding and UI updates. It cannot reproduce a physical Android phone's radio, permission filtering, pairing, signal strength, or background restrictions. The virtual advertiser has a generated address and is not paired to Android. CoreBluetooth can omit or coalesce packets; this is an advertisement relay, not a raw radio capture.

## Requirements

- macOS with Bluetooth enabled and Xcode Command Line Tools installed.
- Python 3.9 or newer; no Python packages are needed.
- Android SDK platform-tools, an emulator with `-rootcanal-hci-port` support, and an installed AVD.
- An APK built locally or downloaded from Releases.

## Run

From the repository root:

```sh
python3 scripts/dev-bluetooth/run.py --apk /path/to/pod-charge-release.apk
```

The launcher compiles the capture helper and reuses the running emulator. If no emulator is running, it starts one with virtual Bluetooth enabled. Choose `--avd NAME` when multiple AVDs are installed. It refuses to start another emulator when one is already running without the required HCI port; close that emulator first and rerun the command.

Allow macOS Bluetooth access if prompted, and open the case near the Mac. The first Apple proximity device is selected for the session. The relay prints packet counts and protocol headers. It preserves the captured manufacturer bytes, including reports for formats the app may reject.

If the app is already installed, omit `--apk`. For a debug APK, also pass `--package dev.podcharge.debug`. Set `ANDROID_HOME` or pass `--sdk PATH` for a nonstandard SDK location. Use `--developer-dir PATH` to select another macOS developer toolchain.

Stop with **Ctrl+C**. Capture and virtual advertising stop; the emulator stays open. If capture becomes silent for three seconds, advertising stops automatically and resumes only when a fresh packet arrives. The app retains its own last-seen/stale timeout.

## Select a device

With multiple sets nearby, list captured devices first:

```sh
python3 scripts/dev-bluetooth/run.py --list-devices
```

This prints JSON containing the local CoreBluetooth identifier, manufacturer bytes, RSSI, and capture time. Stop with Ctrl+C, then select the intended identifier:

```sh
python3 scripts/dev-bluetooth/run.py --device COREBLUETOOTH-UUID
```

An identifier is local to the Mac and can change. CoreBluetooth identifiers and manufacturer payloads can contain sensitive accessory information; inspect them locally rather than attaching raw output to public issues.

## Troubleshoot

- **No capture:** check macOS Bluetooth access for the launching terminal/app, keep the case open with both earbuds inside, and try `--list-devices` to distinguish capture failure from Android decoding failure.
- **Capture state 3 or 4:** Bluetooth is unauthorized or powered off. Enable access or Bluetooth in macOS Settings.
- **Packets relayed, app searching:** check the logged protocol header and model against the decoder. An unknown model or unsupported payload is deliberately rejected. Check Android scan errors with `adb logcat -s PodChargeBluetooth BluetoothLeScanner`.
- **No HCI listener:** close the existing emulator and let the launcher start it with virtual Bluetooth enabled. Some newer emulator releases use different virtual radio tooling; unsupported versions fail with a timeout rather than falling back to fake app data.
- **App not installed:** provide `--apk`; use the matching `--package` for a debug build.
- **Another relay running:** stop the previous launcher with Ctrl+C. One launcher holds an exclusive lock to prevent competing sessions.

Generated binaries, emulator logs, and the session lock live in the ignored `.dev-bluetooth/` directory. Raw captures are not saved automatically. Rootcanal ports are unauthenticated test interfaces; keep them off untrusted networks.

## Check the tooling

```sh
python3 -m unittest discover -s scripts/dev-bluetooth -p 'test_*.py'
```

The tests cover packet preservation, device selection, stale capture rejection, advertisement expiry and recovery, malformed input, and fragmented HCI responses. An end-to-end run additionally requires a Mac, emulator, and real AirPods.
