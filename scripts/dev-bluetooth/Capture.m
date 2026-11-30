#import <Foundation/Foundation.h>
#import <CoreBluetooth/CoreBluetooth.h>

@interface Capture : NSObject<CBCentralManagerDelegate>
@property(nonatomic, strong) CBCentralManager *manager;
@property(nonatomic) NSUInteger count;
@end

@implementation Capture
- (void)centralManagerDidUpdateState:(CBCentralManager *)central {
    fprintf(stderr, "Bluetooth state: %ld\n", (long)central.state);
    if (central.state == CBManagerStatePoweredOn) {
        [central scanForPeripheralsWithServices:nil options:@{CBCentralManagerScanOptionAllowDuplicatesKey:@YES}];
        fprintf(stderr, "Scanning; open the AirPods case.\n");
    } else if (central.state == CBManagerStateUnauthorized || central.state == CBManagerStateUnsupported) {
        fprintf(stderr, "Bluetooth capture unavailable. Check macOS Bluetooth permissions.\n");
        exit(2);
    }
}
- (void)centralManager:(CBCentralManager *)central didDiscoverPeripheral:(CBPeripheral *)peripheral advertisementData:(NSDictionary<NSString *,id> *)advertisementData RSSI:(NSNumber *)RSSI {
    NSData *data = advertisementData[CBAdvertisementDataManufacturerDataKey];
    if (!data || data.length < 3) return;
    const unsigned char *bytes = data.bytes;
    if (bytes[0] != 0x4c || bytes[1] != 0 || bytes[2] != 7) return;
    NSMutableString *hex = [NSMutableString string];
    for (NSUInteger i=0; i<data.length; i++) [hex appendFormat:@"%02x", bytes[i]];
    NSDictionary *packet = @{@"device":peripheral.identifier.UUIDString, @"manufacturer":hex, @"rssi":RSSI,
                              @"capturedAt":@([[NSDate date] timeIntervalSince1970])};
    NSData *json = [NSJSONSerialization dataWithJSONObject:packet options:0 error:NULL];
    fwrite(json.bytes, 1, json.length, stdout);
    fputc('\n', stdout);
    fflush(stdout);
    if (++self.count == 1) fprintf(stderr, "Received first real Apple proximity advertisement.\n");
}
@end

int main(void) {
    @autoreleasepool {
        Capture *capture = [Capture new];
        capture.manager = [[CBCentralManager alloc] initWithDelegate:capture queue:nil];
        [[NSRunLoop mainRunLoop] run];
    }
    return 0;
}
