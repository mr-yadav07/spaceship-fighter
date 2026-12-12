# iot_controller

Native Android app for ESP32 control with two separate experiences:

- **RGB / Switch Controller** — BLE and MQTT device discovery, RGB, switches, effects, brightness and synchronized controls.
- **Aqua Control** — a separate MQTT-only water-level controller UI. It displays ESP32-reported telemetry and sends manual motor requests only after valid water-level telemetry has been received.

## Build Android APK

Every push to `main` runs protocol regression tests and builds the debug APK.

1. Open the repository's **Actions** tab.
2. Open the latest successful **Android APK** run.
3. Download the `iot_controller-debug-apk` artifact.

## Connection settings

- **Hotspot connection:** start or stop the phone's local MQTT broker on port 1883. ESP32 devices must be connected to the phone hotspot.
- **Internet connection:** configure the broker server address, TLS port (default 8883), and Owner key.
- **BLE:** configure the GATT service UUID, command characteristic UUID, events characteristic UUID, and advertised device-name prefix.
- App connection settings are stored locally and can be changed without rebuilding the APK.

## UI and firmware configuration

- **UI Settings:** revolver UI options and Light/Dark theme.
- **Firmware configuration:** generates RGB/Switch ESP32 firmware candidates and network settings. The generator validates supported ESP32 output GPIOs.
- Generated RGB/Switch firmware does **not** implement the water-level MOTOR_SET/WATER_LEVEL extension. Aqua Control requires separately maintained water-level firmware implementing [the water-level contract](docs/WATER-LEVEL-CONTROLLER.md).

## Protocol and firmware

- Android/firmware contract: [docs/ESPControl-BLE-Protocol-v2.md](docs/ESPControl-BLE-Protocol-v2.md)
- MQTT contract: [docs/MQTT-CLOUD-CONTRACT.md](docs/MQTT-CLOUD-CONTRACT.md)
- Water-level integration contract: [docs/WATER-LEVEL-CONTROLLER.md](docs/WATER-LEVEL-CONTROLLER.md)
- Universal ESP32 RGB/Switch firmware: [firmware/esp32-universal-ble](firmware/esp32-universal-ble)
- Android CI runs protocol unit tests before building the APK.
- Firmware CI compiles the PlatformIO ESP32 project. Its hardware hooks are board-specific and must be implemented before flashing a physical controller.

The app discovers RGB/Switch candidates and effect catalogues from device CAPS. Candidate IDs are local to each ESP32. GPIO mapping, LED layout and hardware callbacks belong to the firmware.

Protocol v2 uses the six-byte binary frame envelope. BLE link security is separate and is not enabled by this protocol implementation.
