import json
import socket
import struct
import threading
import time
import unittest
from unittest.mock import patch

from relay import Relay, advertising_payload, command, read_exact


def packet(device='first', captured_at=None):
    return json.dumps({'device': device, 'manufacturer': (bytes.fromhex('4c000719010f2064aa39') + bytes(19)).hex(), 'capturedAt': time.time() if captured_at is None else captured_at})


class RelayTest(unittest.TestCase):
    @patch('relay.command')
    def test_selected_device_is_configured_and_other_devices_are_ignored(self, send):
        relay = Relay(object(), device='second')
        relay.accept(packet('first'), 1)
        send.assert_not_called()
        relay.accept(packet('second'), 2)
        self.assertEqual(relay.count, 1)
        self.assertEqual(send.call_args_list[0].args[1], 0x2005)
        self.assertEqual(send.call_args_list[-1].args[1:], (0x200a, b'\x01'))

    @patch('relay.command')
    def test_stale_capture_and_malformed_input_never_advertise(self, send):
        relay = Relay(object())
        for line in ['invalid json', '{}', packet(captured_at=time.time() - 10)]:
            relay.accept(line, 1)
        send.assert_not_called()
        self.assertEqual(relay.count, 0)

    @patch('relay.command')
    def test_source_silence_disables_advertising_then_fresh_data_resumes(self, send):
        relay = Relay(object())
        relay.accept(packet(), 1)
        relay.expire(3.9)
        self.assertTrue(relay.enabled)
        relay.expire(4)
        self.assertFalse(relay.enabled)
        self.assertEqual(send.call_args.args[1:], (0x200a, b'\x00'))
        relay.accept(packet(), 5)
        self.assertTrue(relay.enabled)
        self.assertEqual(relay.count, 2)

    def test_advertisement_preserves_manufacturer_bytes(self):
        manufacturer = bytes.fromhex('4c000719010f2064aa39') + bytes(19)
        payload = advertising_payload(manufacturer)
        self.assertEqual(len(payload), 32)
        self.assertEqual(payload[:3], bytes([31, 30, 255]))
        self.assertEqual(payload[3:], manufacturer)
        with self.assertRaises(ValueError):
            advertising_payload(manufacturer + b'\x00')

    def test_hci_fragmented_command_complete(self):
        host, controller = socket.socketpair()
        host.settimeout(2)
        controller.settimeout(2)
        requests = []
        def peer():
            try:
                requests.append(read_exact(controller, 4))
                for part in [b'\x04', b'\x0e\x04\x01', b'\x03\x0c\x00']:
                    controller.sendall(part)
            finally:
                controller.close()
        worker = threading.Thread(target=peer)
        worker.start()
        try:
            command(host, 0x0c03)
        finally:
            host.close()
            worker.join(timeout=3)
        self.assertEqual(requests, [struct.pack('<BHB', 1, 0x0c03, 0)])


if __name__ == '__main__':
    unittest.main()
