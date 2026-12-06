# MQTT Cloud Contract

This document defines the MQTT client contract used by the Android app and generated ESP32 firmware.

## Connection settings

- Broker address: configured hostname and TLS port (default port: 8883).
- Authentication: the single Owner Key is sent as both MQTT username and MQTT password.
- Android app: uses Android's system CA trust store and normal TLS hostname verification.
- ESP32: embeds the public Let's Encrypt ISRG Root X1 certificate in generated firmware. The VPS certificate chain must terminate at ISRG Root X1 for this firmware trust anchor to validate it.

The Root CA is public. The VPS private key and each Owner Key remain secret.

## Device identity

Each ESP32 derives a stable 12-character lowercase hexadecimal device ID from its factory MAC address:

- MQTT Client ID: `esp-<mac>`
- Device ID in topics: `<mac>`

No manual Device ID or User ID is entered by the user.

The Android app uses a per-installation MQTT Client ID (`app-<android-id>`) and discovers devices from their published topics.

## Topics

For each ESP32:

- Publish device status/events: `espcontrol/v2/<mac>/up`
- Subscribe to commands: `espcontrol/v2/<mac>/down`

The Android app subscribes to `espcontrol/v2/+/up` and publishes commands to the matching device's `down` topic. ESP32 firmware announces its capabilities and current status at connection and every 10 seconds so an app can discover devices even if it connects to the broker later.

## Required VPS broker authorization

The VPS broker must authenticate the MQTT username/password pair against the Owner Key and enforce owner-scoped topic ACLs:

- An app authenticated with an Owner Key may subscribe only to `up` topics belonging to devices registered to that owner.
- That app may publish only to the corresponding devices' `down` topics.
- An ESP32 authenticated with the same Owner Key may publish only to its own MAC-based `up` topic and subscribe only to its own `down` topic.
- The broker must reject a MAC that is not registered to that Owner Key.

The Android repository contains the MQTT clients and the phone-hotspot local broker. It does not contain the VPS broker/authentication service, so these server-side authentication and ACL rules must be configured in the VPS broker separately.
