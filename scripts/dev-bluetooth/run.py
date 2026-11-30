#!/usr/bin/env python3
"""Run a live AirPods BLE relay from macOS into one Android emulator."""
import argparse
import fcntl
import os
from pathlib import Path
import platform
import socket
import subprocess
import sys
import time

from relay import relay_stream

TOOLS = Path(__file__).resolve().parent
ROOT = TOOLS.parent.parent
STATE = ROOT / '.dev-bluetooth'


def run(*args):
    return subprocess.run([str(a) for a in args], check=True, text=True, capture_output=True).stdout.strip()


def wait_until(check, description, seconds=120):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        if check():
            return
        time.sleep(1)
    raise RuntimeError(f'Timed out waiting for {description}; inspect {STATE / "emulator.log"}')


def hci_ready(port):
    try:
        with socket.create_connection(('127.0.0.1', port), timeout=1):
            return True
    except OSError:
        return False


def ensure_emulator(adb, emulator, avd, port):
    devices = run(adb, 'devices').splitlines()[1:]
    emulators = [line.split()[0] for line in devices if line.startswith('emulator-')]
    if len(emulators) > 1:
        raise RuntimeError('Multiple emulators are running. Keep one running before starting the relay.')
    if emulators:
        serial = emulators[0]
        if not hci_ready(port):
            raise RuntimeError(f'{serial} has no HCI listener on port {port}. Close it yourself, then rerun; the launcher will start one with virtual Bluetooth enabled.')
    else:
        available = run(emulator, '-list-avds').splitlines()
        if avd is None:
            if len(available) != 1:
                raise RuntimeError('Choose an AVD with --avd. Available: ' + ', '.join(available))
            avd = available[0]
        if avd not in available:
            raise RuntimeError(f'AVD {avd!r} does not exist')
        serial = 'emulator-5554'
        log = open(STATE / 'emulator.log', 'ab', buffering=0)
        subprocess.Popen([str(emulator), '-avd', avd, '-port', '5554', '-rootcanal-hci-port', str(port), '-no-snapshot-save', '-no-boot-anim'], stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        log.close()
    def booted():
        try:
            return run(adb, '-s', serial, 'shell', 'getprop', 'sys.boot_completed') == '1'
        except subprocess.CalledProcessError:
            return False
    wait_until(booted, 'Android boot')
    wait_until(lambda: hci_ready(port), 'the virtual Bluetooth controller', 15)
    return serial


def capture_helper(developer_dir):
    developer = Path(developer_dir)
    compiler = developer / 'usr/bin/clang'
    sdk = developer / 'SDKs/MacOSX.sdk'
    if not sdk.exists():
        sdk = developer / 'Platforms/MacOSX.platform/Developer/SDKs/MacOSX.sdk'
    if not compiler.exists() or not sdk.exists():
        raise RuntimeError('Install Xcode Command Line Tools or pass --developer-dir with a compiler and macOS SDK.')
    helper = STATE / 'capture'
    sources = [TOOLS / 'Capture.m', TOOLS / 'Info.plist']
    if not helper.exists() or any(p.stat().st_mtime > helper.stat().st_mtime for p in sources):
        print('Compiling CoreBluetooth capture helper...', flush=True)
        subprocess.run([str(compiler), '-fobjc-arc', '-isysroot', str(sdk), '-framework', 'Foundation', '-framework', 'CoreBluetooth', str(sources[0]), f'-Wl,-sectcreate,__TEXT,__info_plist,{sources[1]}', '-o', str(helper)], check=True)
    return helper


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--avd', help='AVD name; automatically chosen when only one is installed')
    parser.add_argument('--apk', type=Path, help='APK to install; otherwise reuse the installed app')
    parser.add_argument('--package', default='dev.podcharge', help='Use dev.podcharge.debug for a debug APK')
    parser.add_argument('--device', help='CoreBluetooth UUID from captured device listings')
    parser.add_argument('--list-devices', action='store_true', help='Print capture JSON without starting an emulator or relaying')
    parser.add_argument('--hci-port', type=int, default=16402)
    parser.add_argument('--stale-seconds', type=float, default=3)
    parser.add_argument('--sdk', type=Path, default=Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or Path.home() / 'Library/Android/sdk'))
    parser.add_argument('--developer-dir', default='/Library/Developer/CommandLineTools')
    args = parser.parse_args()
    if platform.system() != 'Darwin':
        parser.error('Live capture requires macOS CoreBluetooth.')
    if not 1 <= args.hci_port <= 65535 or not 0 < args.stale_seconds <= 30:
        parser.error('Use a valid HCI port and a stale timeout greater than 0 and at most 30 seconds.')
    if args.apk and not args.apk.is_file():
        parser.error('--apk does not exist')
    os.umask(0o077)
    STATE.mkdir(mode=0o700, exist_ok=True)
    with open(STATE / 'relay.lock', 'w') as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            raise RuntimeError('A dev relay is already running. Stop it with Ctrl+C before starting another.')
        helper = capture_helper(args.developer_dir)
        if args.list_devices:
            subprocess.run([str(helper)], check=True)
            return
        adb = args.sdk / 'platform-tools/adb'
        emulator = args.sdk / 'emulator/emulator'
        if not adb.is_file() or not emulator.is_file():
            raise RuntimeError('Android SDK tools not found; set ANDROID_HOME or pass --sdk.')
        serial = ensure_emulator(adb, emulator, args.avd, args.hci_port)
        if args.apk:
            print(run(adb, '-s', serial, 'install', '-r', args.apk.resolve()))
        for permission in ['BLUETOOTH_SCAN', 'BLUETOOTH_CONNECT']:
            run(adb, '-s', serial, 'shell', 'pm', 'grant', args.package, 'android.permission.' + permission)
        run(adb, '-s', serial, 'shell', 'am', 'start', '-n', args.package + '/dev.podcharge.MainActivity')
        print(f'Relaying to {serial}. Open the case. Ctrl+C stops capture and advertising; the emulator stays open.', flush=True)
        process = subprocess.Popen([str(helper)], stdout=subprocess.PIPE)
        try:
            relay_stream(process.stdout, args.hci_port, args.device, args.stale_seconds)
        finally:
            process.terminate()
            process.wait(timeout=5)
            process.stdout.close()
        if process.returncode not in (0, -15):
            raise RuntimeError(f'Capture helper exited with status {process.returncode}; check Bluetooth permissions.')


if __name__ == '__main__':
    try:
        main()
    except KeyboardInterrupt:
        print('\nRelay stopped.', file=sys.stderr)
    except (OSError, RuntimeError, subprocess.SubprocessError) as error:
        print(f'Error: {error}', file=sys.stderr)
        sys.exit(1)
