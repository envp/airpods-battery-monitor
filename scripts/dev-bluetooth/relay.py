"""Relay live CoreBluetooth JSON lines into an emulator's Rootcanal HCI port."""
import hashlib
import json
import os
import selectors
import socket
import struct
import sys
import math
import time


def log(message):
    print(message, file=sys.stderr, flush=True)


def read_exact(connection, length):
    data = bytearray()
    while len(data) < length:
        part = connection.recv(length - len(data))
        if not part:
            raise ConnectionError('Emulator HCI disconnected')
        data.extend(part)
    return bytes(data)


def command(connection, opcode, payload=b''):
    connection.sendall(struct.pack('<BHB', 1, opcode, len(payload)) + payload)
    while True:
        if read_exact(connection, 1) != b'\x04':
            raise RuntimeError('Unexpected HCI packet type')
        event, length = read_exact(connection, 2)
        result = read_exact(connection, length)
        if event == 0x0e and len(result) >= 4 and result[1:3] == struct.pack('<H', opcode):
            if result[3] != 0:
                raise RuntimeError(f'HCI {opcode:#x} failed: {result[3]:#x}')
            return


def parse_packet(line):
    packet = json.loads(line)
    device = packet['device']
    if not isinstance(device, str) or not device:
        raise ValueError('Missing device identifier')
    manufacturer = bytes.fromhex(packet['manufacturer'])
    if not 3 <= len(manufacturer) <= 29 or manufacturer[:3] != b'\x4c\x00\x07':
        raise ValueError('Not a supported legacy Apple proximity advertisement')
    return device, manufacturer


def advertising_payload(manufacturer):
    advertisement = bytes([len(manufacturer) + 1, 0xff]) + manufacturer
    if len(advertisement) > 31:
        raise ValueError('Advertisement exceeds legacy 31-byte limit')
    return bytes([len(advertisement)]) + advertisement.ljust(31, b'\x00')


class Relay:
    def __init__(self, controller, device=None, stale_seconds=3):
        self.controller = controller
        self.selected = device
        self.stale_seconds = stale_seconds
        self.enabled = False
        self.last_received = 0
        self.count = 0

    def stop_advertising(self):
        if self.enabled:
            command(self.controller, 0x200a, b'\x00')
            self.enabled = False

    def expire(self, now):
        if self.enabled and now - self.last_received >= self.stale_seconds:
            self.stop_advertising()
            log('Capture stale; virtual advertising stopped.')

    def accept(self, line, now):
        try:
            captured_at = json.loads(line)['capturedAt']
            if not isinstance(captured_at, (float, int)) or not math.isfinite(captured_at):
                raise ValueError('Invalid capture timestamp')
            if not 0 <= time.time() - captured_at <= self.stale_seconds:
                log('Skipped stale capture.')
                return
            device, manufacturer = parse_packet(line)
        except (ValueError, KeyError, TypeError, UnicodeError) as error:
            log(f'Skipped malformed capture: {error}')
            return
        if self.selected is not None and device != self.selected:
            return
        if self.count == 0:
            self.selected = device
            address = bytearray(hashlib.sha256(device.encode()).digest()[:6])
            address[5] |= 0xc0
            command(self.controller, 0x2005, bytes(address))
            command(self.controller, 0x2006, struct.pack('<HHBBB6sBB', 0xa0, 0xa0, 3, 1, 0, bytes(6), 7, 0))
            log(f'Selected device {device}. Use --device to select a different captured device.')
        self.stop_advertising()
        command(self.controller, 0x2008, advertising_payload(manufacturer))
        command(self.controller, 0x200a, b'\x01')
        self.enabled = True
        self.last_received = now
        self.count += 1
        if self.count == 1 or self.count % 25 == 0:
            # Omit encrypted payload bytes and Bluetooth addresses from diagnostics.
            header = manufacturer[2:7].hex(' ')
            log(f'Relayed {self.count} packets; manufacturer length={len(manufacturer)}, header={header}.')


def relay_stream(source, port=16402, device=None, stale_seconds=3):
    """Use unbuffered reads so selector readiness never strands buffered JSON lines."""
    with socket.create_connection(('127.0.0.1', port), timeout=5) as controller:
        command(controller, 0x0c03)
        relay = Relay(controller, device, stale_seconds)
        buffered = b''
        with selectors.DefaultSelector() as selector:
            selector.register(source, selectors.EVENT_READ)
            try:
                while True:
                    relay.expire(time.monotonic())
                    if not selector.select(timeout=0.25):
                        continue
                    chunk = os.read(source.fileno(), 65536)
                    if not chunk:
                        break
                    buffered += chunk
                    while b'\n' in buffered:
                        line, buffered = buffered.split(b'\n', 1)
                        relay.accept(line, time.monotonic())
                    if len(buffered) > 65536:
                        raise ValueError('Capture line exceeds 64 KiB')
            finally:
                try:
                    relay.stop_advertising()
                except (OSError, RuntimeError):
                    pass
                log(f'Relay finished after {relay.count} forwarded packets.')
