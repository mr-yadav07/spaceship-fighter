# Water Level Controller — App and Firmware Integration

## Scope and ownership

The Water Level Controller is Page 2 of the Android app. It is MQTT-only. The existing RGB Controller remains Page 1 and retains its existing RGB protocol, controls, and state model.

Aqua Control uses the existing binary Protocol V2 frame envelope over MQTT only. The RGB Controller continues to support BLE and MQTT. Aqua does not scan or connect to water controllers over BLE.

**Firmware Code Generator is intentionally out of scope.** Do not add water-level candidates, motor GPIO fields, sensor configuration, or generated water-level code to `FirmwareCodeGenerator.kt` or its UI. The water-level ESP32 firmware is authored and maintained separately.

The generic RGB/Switch Firmware Code Generator and universal RGB firmware do not implement `MOTOR_SET` or `WATER_LEVEL`. A separate water-level ESP32 firmware is required; it must implement this contract before Aqua Control can operate a motor. The repository currently documents this integration contract but does not provide sensor- or motor-specific firmware because those details are board-specific.\n\nThe ESP32 owns all hardware and safety behavior:
- Sensor sampling and conversion to percentage.
- Motor relay/driver GPIO and electrical behavior.
- Automatic fill/stop decisions.
- Dry-run, overflow, sensor-fault, and timeout protections.
- Estimation of remaining fill time.

The Android app only sends a manual motor request and displays telemetry reported by the ESP32. The app must never infer that a motor command succeeded from the act of sending it.

## App architecture

| Layer | Responsibility |
|---|---|
| `ProtocolV2.kt` | Binary frame IDs, motor command encoding, telemetry parsing |
| `Models.kt` | Immutable `WaterLevelState` exposed on `DeviceInfo` |
| `DeviceHub.kt` | Route motor command through the connected device's active BLE/MQTT transport; accept telemetry |
| `ControlViewModel.kt` | Persist the selected water-controller device and expose discovery/connection/control actions |
| `MainScreen.kt` | Page 2 tank display, motor status, controls and time values |
| `MqttTransport.kt` / `LocalMqttBroker.kt` | Carry the unchanged binary Protocol V2 frames for Aqua Control |
 
No water-level-specific GPIO or sensor details belong in the Android app.

## Binary protocol extension

The standard six-byte Protocol V2 header remains unchanged:

| Offset | Size | Meaning |
|---|---:|---|
| 0 | 1 | Magic `0xEC` |
| 1 | 1 | Magic `0x53` |
| 2 | 1 | Version `2` |
| 3 | 1 | Message type |
| 4 | 2 | Payload length, unsigned LE |
| 6 | N | Payload |

Existing message IDs and payloads are not modified.

### MOTOR_SET — App to ESP32 (`0x14`)

Exactly one payload byte:

| Offset | Type | Meaning |
|---|---|---|
| 0 | u8 | `0` = request motor OFF; `1` = request motor ON |

The firmware must reject any other payload length or value. The command is a request, not an acknowledgement and not proof of motor state. Firmware safety logic may refuse or override the request.

### WATER_LEVEL — ESP32 to App (`0x23`)

Exactly 14 payload bytes, unsigned little-endian:

| Offset | Size | Field | Meaning |
|---|---:|---|---|
| 0 | 1 | `levelPercent` | Tank level, 0–100 |
| 1 | 1 | `motorOn` | Actual motor state: 0=OFF, 1=ON |
| 2 | 4 | `lastMotorOnAgoSeconds` | Seconds since motor most recently changed to ON |
| 6 | 4 | `motorRuntimeSeconds` | Duration of the current ON run; 0 when motor is OFF |
| 10 | 4 | `remainingFillSeconds` | ESP32's estimated time to full tank |

All u32 values are little-endian. `0xFFFFFFFF` means unavailable/unknown for the time fields. It must be rendered as “—”, not as a very large duration. A never-started motor should report unknown for last-start age.

Validation:
- Payload length must be exactly 14.
- Percentage must be 0–100.
- Motor state must be 0 or 1.
- Invalid telemetry must not replace the last valid state.
- Unknown time values use the sentinel above.
- The app does not calculate or extrapolate remaining fill time; it displays the ESP32-provided value.

### Transport and feedback

Aqua Control sends and receives complete Protocol V2 frame bytes over MQTT only. No transport-specific water-level JSON is allowed.

The ESP32 should publish WATER_LEVEL:
- After the app requests a status snapshot (see below).
- When water level or actual motor state changes.
- Periodically while connected, so the app can detect stale telemetry.

The app sends the existing `STATUS_REQUEST` (`0x21`) after connection. The water-level firmware integration must answer with a current WATER_LEVEL frame in addition to any existing RGB/switch STATUS frame. The water-level data is a dedicated message, not a SWITCH entry.

A command does not update the displayed motor state. Only a valid WATER_LEVEL frame updates `motorOn`. If the motor cannot turn on, the ESP32 reports its actual OFF state.

## UI behavior

- Horizontal swipe moves between Page 1 (RGB) and Page 2 (Water Level Controller); bottom page indicators also switch pages.
- Page 1's RGB layout and controls are not to be redesigned as part of this feature.
- Page 2 lists MQTT-discovered/paired ESP32 devices even while disconnected and lets the user explicitly select, connect, disconnect, or forget one. BLE scanning is not part of Aqua Control.
- The selected device is persisted across app restarts. A connected device is recognized as a water controller only after it sends valid WATER_LEVEL telemetry.
- Page 2 displays tank percentage and a proportional tank fill visual.
- Page 2 displays actual motor state, last motor start age, current motor runtime, and remaining fill estimate.
- Manual ON/OFF buttons send MOTOR_SET requests to the selected live water-level controller.
- Sending a command must not optimistically change the displayed motor status.
- Device discovery and selection remain available without a connection. Motor controls remain visible but disabled until the explicitly selected MQTT device is connected and has supplied valid water-level telemetry.
- If no live water-level telemetry is available, show an unavailable state rather than zero or demo/fabricated values.
- Refresh requests the existing STATUS_REQUEST; it does not fabricate telemetry.

The UI uses an explicit, persisted device selection. The user can choose a discovered ESP32 before connecting; after connection, valid WATER_LEVEL telemetry confirms that it implements the water-controller contract. The app never silently switches to another device.

## Firmware implementation contract

The separately maintained water-level ESP32 firmware must:
1. Preserve the existing Protocol V2 frame header and all existing RGB/switch/effect behavior.
2. Parse MOTOR_SET only when its payload is exactly one byte and value is 0 or 1.
3. Pass the request to its motor-control state machine; never bypass safety interlocks.
4. Read actual motor output/feedback and report that state in WATER_LEVEL.
5. Compute tank percentage from its configured sensor.
6. Compute remaining fill time on the ESP32 and report it; do not expect the app to derive it.
7. Track last motor start age and current run duration.
8. Report unknown time fields with `0xFFFFFFFF`.
9. Reject malformed frames without applying partial commands.
10. Keep overflow prevention, dry-run prevention, sensor-fault handling, and maximum-run timeout local to the ESP32.

Sensor type, calibration, motor driver, GPIO mapping, active-high/active-low relay behavior, and fill-rate algorithm are board-specific and must be documented in the firmware's own README/configuration. They must not be guessed in the Android app.

## Change boundaries

Allowed:
- Additive Protocol V2 message IDs and parser/model handling for water telemetry.
- A dedicated motor command path through DeviceHub.
- Water-level-specific UI state and Page 2.
- Documentation and protocol tests for the new frame types.

Not allowed for this feature:
- Editing the RGB screen's controls or RGB payload definitions.
- Changing existing RGB candidate IDs, message IDs, or byte layouts.
- Adding water-level configuration to the Firmware Code Generator.
- Moving sensor/motor safety logic into Android.
- Treating a queued/sent command as actual motor state.

## Verification checklist

- Existing Android debug build succeeds.
- Existing RGB BLE control, RGB transitions, effects, switch control, and MQTT routing remain unchanged.
- Page 1 renders as before.
- Swipe and page indicators switch between the two pages.
- Valid WATER_LEVEL frames update only water-level UI state.
- Invalid length, percentage, or motor-state values are rejected.
- MOTOR_SET payload is exactly one byte and binary.
- UI motor state changes only after ESP32 telemetry.
- STATUS_REQUEST results in a water-level snapshot from compatible firmware.
- Aqua Control carries the same binary frames over MQTT (phone-hotspot local broker or cloud TLS broker).
- Firmware Code Generator source and UI remain unchanged.
- Hardware safety behavior is verified on the target ESP32 before operating a real motor.
