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

### Wi-Fi
1. Run `python server.py` from the desktop E2EE repository.
2. Find the laptop's Wi-Fi IPv4 address (Linux: `ip -br addr`).
3. Connect both devices to the same Wi-Fi network.
4. Allow inbound TCP port 5000 on the laptop firewall for the private LAN only.
5. Enter the laptop IP, port `5000`, and a unique username in the app, then tap **Connect to Python relay**.
6. Refresh online users, then send private, public-room, or group messages.

### Bluetooth
Follow the **Android phone to Linux laptop** steps in the Direct Bluetooth section below.

Do not expose port 5000 directly to the public internet.

## Protocol compatibility

The app registers with `REGISTER`, consumes `USER_LIST`, and supports `SEND`, `PUBLIC_SEND`, `GROUP_CREATE`, `GROUP_LIST`, and `GROUP_SEND`. Ciphertext is Base64 encoded to match the Python client. The Bluetooth laptop bridge passes RFCOMM sockets to the same Python `handle_client` implementation, so the protocol and cryptography do not fork.

## Direct Bluetooth

### Android phone to Linux laptop (same E2EE relay)

The desktop repository includes `bluetooth_server.py`, which exposes the existing Python relay protocol over Bluetooth Classic RFCOMM:
1. On Ubuntu, install Bluetooth support: `sudo apt install bluez python3-bluez`.
2. Pair the phone with the laptop in the operating system's Bluetooth settings. Keep the laptop adapter on and discoverable while pairing.
3. From the desktop E2EE repository folder, start the Bluetooth listener with `sudo python3 bluetooth_server.py`. It advertises the RFCOMM service UUID used by the Android app.
4. In Android Settings, confirm the laptop is paired. In the app, enter the laptop Bluetooth MAC address and tap **Connect to Linux laptop over Bluetooth**.
5. Once the app receives the online-user list, private, public-room, and group messages use the Bluetooth link. No Wi-Fi IP is required.

### Android phone to another Android phone (direct chat)

1. Pair the two Android phones in Android Settings first.
2. On phone A, tap **Start Bluetooth server / wait for peer**.
3. On phone B, enter phone A's paired Bluetooth MAC address and tap **Connect to paired phone (direct Bluetooth)**.
4. Grant the Bluetooth permissions when Android asks.
5. After the peer identity appears in the activity log, send a message with **Send direct Bluetooth message**.

Both Bluetooth modes support one active peer per app instance. Bluetooth is only the transport: message bodies are encrypted locally with the recipient's SealedBox public key. Pairing is not treated as proof that the received E2EE identity is genuine, so verify identity fingerprints out-of-band before trusting a peer.

## Security notes

This is a learning prototype, not a production messenger. The Python relay does not authenticate accounts or verify public-key ownership. SealedBox encrypts to a recipient but does not authenticate the sender. There is no forward secrecy, replay protection, offline delivery, or verified key directory. Verify fingerprints out-of-band before trusting a contact.

## Build check

A GitHub Actions workflow builds the debug APK on pushes and pull requests. A green workflow confirms compilation, not successful phone-to-laptop or phone-to-phone interoperability.

## Test status

The source has not yet been tested on physical Android devices or against a running laptop relay in this environment. Bluetooth RFCOMM requires two paired physical devices for meaningful verification. Treat this as an initial learning prototype, not a production messenger.
