# E2EE Android

Native Kotlin Android client for the companion Python relay in [amir-rjb/E2EE](https://github.com/amir-rjb/E2EE).

## Current milestone (0.1.0)

- Android Studio / Kotlin project (min Android 7.0 / API 24).
- TCP client using the relay's newline-delimited JSON protocol.
- Stable UUID identity and NaCl public/private keypair.
- Uses libsodium `crypto_box_seal` / `crypto_box_seal_open`, the same SealedBox construction used by PyNaCl on the desktop client.
- Private messages and per-member encrypted group messages.
- Private key is encrypted at rest with an AES-GCM key held by Android Keystore.
- Relay receives ciphertext only.

## Open in Android Studio

1. Clone or download this repository.
2. Open the project root (the folder containing `settings.gradle.kts`) in Android Studio.
3. Install Android SDK Platform 35 and a Java 17 compatible Android Studio toolchain.
4. Let Gradle sync and build the app.
5. Install it on an Android device.

## Connect phone to laptop

1. Run the Python relay from the desktop repository: `python server.py`.
2. Find the laptop's Wi-Fi LAN address (on Linux: `ip -br addr`; use the IPv4 address of the Wi-Fi interface).
3. Make sure the phone and laptop are on the same Wi-Fi network.
4. Allow inbound TCP port 5000 on the laptop firewall for the private LAN only.
5. In the app, enter the laptop IP, port `5000`, and a unique username, then tap Connect.
6. Refresh online users, copy a recipient ID, and send a private message.

Do not expose port 5000 directly to the public internet.

## Protocol compatibility

The app registers with `REGISTER`, consumes `USER_LIST`, and supports `SEND`, `GROUP_CREATE`, `GROUP_LIST`, and `GROUP_SEND`. Ciphertext is Base64 encoded to match the Python client.

## Bluetooth

Bluetooth transport is **not included in this first commit**. It needs a separate RFCOMM transport implementation, Android 12+ runtime permissions, discovery/pairing UX, and device-to-device tests. It will reuse the same encryption layer; Bluetooth pairing alone is not treated as proof of the sender's E2EE identity.

## Security notes

This is a learning prototype, not a production messenger. The Python relay does not authenticate accounts or verify public-key ownership. SealedBox encrypts to a recipient but does not authenticate the sender. There is no forward secrecy, replay protection, offline delivery, or verified key directory. Verify fingerprints out-of-band before trusting a contact.

## Test status

Source files are committed, but this environment has not run an Android Gradle build or tested against a physical Android device and the laptop relay. Treat the first milestone as needing build/device verification.
