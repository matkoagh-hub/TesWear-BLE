# TesWear BLE 0.4.0-session-test

Wear OS BLE-only diagnostic prototype for an owner-authorized Tesla. No INTERNET permission. No phone required at runtime.

**Not a working passive Phone Key.** The switch establishes an authenticated command session and listens for vehicle authentication requests without responding to them. It does not unlock, lock or authorize driving automatically. No vehicle or watch hardware testing has occurred. Keep the original key card with you. Manual commands require vehicle-approved key enrollment and the diagnostic switch to be off.

## Build
GitHub Actions → Build Wear OS APK → download TesWear-BLE-debug artifact if successful.

## Test
Set a PIN on the watch, grant Nearby devices and notification permissions, enter VIN, Add key and approve with original card, then Verify key. Turn off phone Bluetooth. Enable Phone Key – test and observe counters while pulling the handle. This test will not unlock the car. Disable the switch afterward.
