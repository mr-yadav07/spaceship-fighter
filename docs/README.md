# ESP Control Studio — project notes

The Android app keeps the existing Compose UI and supports BLE, phone-hotspot MQTT, and VPS TLS MQTT.

## Architecture
- UI: existing Main v2 screens, Revolver menu, device lists, RGB/switch controls, effects and firmware configuration panels. Water Level Controller is a separate Page 2; RGB remains Page 1.
- BLE transport: native Android GATT client in `BleTransport.kt`.
- MQTT transports: phone-hotspot local broker and TLS VPS client, both carrying the same Protocol v2 frames.
- Protocol: compact binary BLE/MQTT v2 codec in `ProtocolV2.kt`. Water-level telemetry and manual motor requests are additive binary message types; see [Water Level Controller](WATER-LEVEL-CONTROLLER.md).
- DeviceHub: device discovery, per-device candidate capabilities, sparse commands, state feedback and per-candidate latest-value-wins coalescing.
- Firmware: universal ESP32 BLE adapter in `firmware/esp32-universal-ble`.

## Device model
Each ESP32 advertises `ESPC-<12 hex ID>`, then provides CAPS after the app connects. CAPS contains its display name, switch/RGB candidates, LED counts and effect catalogue. Candidate IDs are local to that ESP32; the app always scopes commands to the connected device.

## State and command behavior
- Switch commands carry candidate ID and ON/OFF.
- RGB commands carry candidate ID, RGB, brightness and independent power state.
- Effect commands carry candidate ID, effect ID and speed; effect ID 0 stops.
- App queues latest unsent value per candidate and does not overwrite other candidates.
- Firmware validates a complete batch before applying it. Hardware hooks report success only after application.
- Firmware sends consolidated delta feedback 500 ms after the latest applied change. App requests a full status snapshot after connecting.

## Water Level Controller
The water-level page consumes dedicated ESP32 telemetry and sends a manual motor request. Sensor sampling, motor GPIO, automatic control, overflow/dry-run protection, and fill-time estimation remain firmware responsibilities. The feature's binary packet contract and app integration are documented in [WATER-LEVEL-CONTROLLER.md](WATER-LEVEL-CONTROLLER.md). The existing Firmware Code Generator is intentionally unchanged; water-level firmware is maintained separately.

## Firmware configuration
Edit the candidate/effect descriptor arrays in the firmware. Implement the hardware apply hooks and state readers for the actual board. GPIO mapping and LED driver choices remain firmware-side; the Android app does not assume fixed GPIOs or fixed candidate counts.

## Security boundary
- BLE Protocol v2 does not transmit or use an Owner Key; BLE pairing/bonding is a separate configuration choice.
- MQTT uses the Owner Key as its single credential (the MQTT username and password are both derived from that same key).
- VPS MQTT runs over TLS. Android uses its system trust store; generated ESP32 firmware embeds Let's Encrypt ISRG Root X1 and therefore requires the VPS certificate chain to terminate at that root.
- ESP32 identity is derived automatically from its factory MAC address and used in its MQTT Client ID and per-device topics.
- The VPS broker must enforce Owner-Key-to-device authorization and topic ACLs. See [MQTT Cloud Contract](MQTT-CLOUD-CONTRACT.md). The VPS service itself is not part of this Android repository.

## Build
- Android: GitHub Actions workflow **Android APK**.
- ESP32: PlatformIO project under `firmware/esp32-universal-ble`; GitHub Actions workflow **ESP32 Firmware**.
