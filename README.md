# Mobile Money Fuel Tracker: Android Gateway

PumpSync Gateway is the Android app that captures merchant mobile-money notification SMS from trusted senders, queues them offline in Room, and syncs them to the Mobile Money Fuel Tracker API. The API and station dashboard live in the separate `mobile-money-fuel-tracker-dashboard` repository.

PumpSync is not an official MTN product, approved integration, or partnership. The app verifies notification evidence; it does not initiate payments. All included messages, people, and numbers are fictional.

> Release builds pair each phone with a one-time code and store the device token encrypted (Android Keystore). Debug builds still accept a manually entered development token. Production hosting (custom domain, production sign-in) is not set up yet; releases currently point at the staging API in `config/production.properties`.

## Build and test

Requires JDK 17 and Android SDK 36. Open the project in Android Studio, or:

```bash
./gradlew test
./gradlew assembleDebug
./gradlew connectedAndroidTest   # emulator/device
```

Copy the relevant lines from `local.properties.example` into `local.properties` (gitignored) to bake the backend URL, device token and device identifier into **debug** builds. Release builds never read them.

## First launch (debug build)

Release builds are set up differently; see [Releasing to Google Play](#releasing-to-google-play).

1. Allow SMS reception.
2. Open **Settings** and set the backend URL (`http://10.0.2.2:8000/` for the Android Emulator).
3. Set the device ID (seeded: `demo-gateway-001`) and the gateway token (`MMFT_GATEWAY_DEVICE_TOKEN` on the API).
4. Under **Trusted SMS senders**, add the exact originating number or sender ID. Messages from other senders are not stored.
5. Save. Queued messages retry automatically.

Emulator test:

```bash
adb emu sms send 256770000000 "You have received UGX 100,000 from JOHN DOE at 2026-08-10 17:20:25. Fee: 0. Message: Till:33220001. New balance is: UGX 500,000. Transaction ID: EMUTEST001. Download MoMo App https://example.test/momo to get 500MBs."
```

## Physical phone and local backend

For a physical phone, connect it by USB, accept its debugging prompt, and create an ADB reverse
tunnel:

```bash
adb devices -l
adb reverse tcp:8000 tcp:8000
adb reverse --list
```

The reverse list must include `tcp:8000 tcp:8000`. Set the app's backend URL to
`http://localhost:8000/` and save. Each developer runs the same commands against their own connected
device and local backend; no developer-specific IP address belongs in the project configuration.
Recreate the reverse tunnel after disconnecting/reconnecting the phone, rebooting it, or restarting
the ADB server.

The development station ID is displayed/configurable for future device provisioning but the backend derives station scope from the authenticated gateway device.

The trusted-sender list controls which incoming SMS messages PumpSync captures. It accepts
equivalent Ugandan `07…`, `256…`, and `+256…` phone formats and case-insensitive alphanumeric IDs.
When the list is empty, new SMS messages are ignored by PumpSync but remain in the phone's normal
Messages app. Contact selection uses the system picker without broad contacts permission. Sender
filtering is not proof of payment or sender authenticity and must not be presented as such.

## Emulator SMS testing

With the emulator running and PumpSync Gateway installed, grant the runtime permission and use:

```bash
adb emu sms send 256770000000 "You have received UGX 100,000 from JOHN DOE at 2026-08-10 17:20:25. Fee: 0. Message: Till:33220001. New balance is: UGX 500,000. Transaction ID: EMUTEST001. Download MoMo App https://example.test/momo to get 500MBs."
```

Add the synthetic origin to **Trusted SMS senders** first. For a local MTN test, also set
`MMFT_MTN_SMS_SENDERS='["256770000000"]'` on the development API. Use a fresh transaction ID
and a receipt time after the account and gateway binding were verified. Both the binding
and the provider sender list are necessary for a receipt to become visible to a branch.

### Airtel and future layouts

Use a separate gateway exclusively bound to the test Airtel account. Set
`MMFT_AIRTEL_SMS_SENDERS='["256700000000"]'` on the local API, restart it, and add that
same fictional origin to **Trusted SMS senders** on the emulator. Send these two messages.

```bash
adb emu sms send 256700000000 "RECEIVED. TID900000000001 UGX 100,000 from 700000000 referenceDEMOUG01 0000000000001. BalUGX 1,200,000"
adb emu sms send 256700000000 "Synthetic future format"
```

Both should synchronise. The backend attributes the first to the verified account, with an
unassigned pump. The second is available only for restricted review. Change the TID for
each independent payment. These numbers are test data. For real onboarding, independently
verify each origin, configure the appropriate provider list on the API and add the same
origin to the phone. For dual SIM, pair once before linking. Check a known delivery to each merchant SIM
in Received messages. Enter each distinct receiving subscription ID with its verified
account in the dashboard. If either ID is unavailable, use dedicated phones.

## Capture, retry and upgrades

The receiver checks the originating address, joins multipart SMS in order and writes the
sender, body and timestamp unchanged to Room. Every authorised delivery is queued, even
if its content is unfamiliar or repeated. WorkManager posts the existing device identifier,
sender, body, receipt time and available subscription ID with the gateway bearer token. Failed uploads retry. An API
acknowledgement, including a duplicate or review response, completes delivery. The Messages
screen reports the sender (masked for numbers), time and delivery state. Synchronisation
does not confirm payment.

Room v4 adds a nullable receiving subscription ID and retains row IDs, original evidence, delivery state, server acknowledgements, upload
errors and creation times. Upgrades from v1 use the existing v1 to v2 migration first.
The database name, credentials, settings, trusted senders and unique WorkManager job name
remain unchanged. Upgrade in place with the same application ID and signing key. Clearing
data or uninstalling discards the queue.

The backend owns parsing, provider and format recognition, validation, duplicate detection
and test fixtures. New layouts from an already trusted origin need only an API change.
Run `./gradlew test assembleDebug` for sender and upload checks and
`./gradlew connectedDebugAndroidTest` on a disposable emulator for both historical schema upgrades.

## Releasing to Google Play

Release builds differ from debug builds on purpose:

- The backend URL comes from `config/production.properties` (override with `MMFT_RELEASE_BACKEND_URL`). The build fails unless it is an `https://` URL ending in `/`, and release network config allows no cleartext at all.
- No device token or identifier is compiled in. The phone is paired at runtime: an administrator generates a one-time code under **Gateways** on the dashboard, and the user enters it on the app's Status screen. Pairing codes last 15 minutes and work once.
- R8 and resource shrinking are on (`app/proguard-rules.pro`). The Settings screen hides the manual URL/token fields.

Bump `versionCode` in `app/build.gradle.kts` for every upload; Play rejects a repeated code.

### One-time signing setup

Create an upload key and keep a backup somewhere safe and private (losing it means a Play support request):

```bash
keytool -genkeypair -v -keystore upload-keystore.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

Enrol in Play App Signing in Play Console and upload with this key. Never commit the keystore.

### Build a bundle locally

Set these environment variables (or the matching `uploadKeystore*` / `uploadKey*` lines in `local.properties`):

```bash
export MMFT_UPLOAD_KEYSTORE_FILE=/path/to/upload-keystore.jks
export MMFT_UPLOAD_KEYSTORE_PASSWORD=...
export MMFT_UPLOAD_KEY_ALIAS=upload
export MMFT_UPLOAD_KEY_PASSWORD=...
./gradlew bundleRelease     # app/build/outputs/bundle/release/app-release.aab
```

Without them the bundle is built unsigned, which is fine for checking the build but cannot be uploaded.

### Build in CI

Pushes to `main` and `v*` tags run the `release` job in `.github/workflows/android.yml`, which uploads `app-release.aab` as a workflow artifact. Add these repository secrets first:

| Secret | Value |
|---|---|
| `MMFT_UPLOAD_KEYSTORE_BASE64` | `base64 -w0 upload-keystore.jks` |
| `MMFT_UPLOAD_KEYSTORE_PASSWORD` | keystore password |
| `MMFT_UPLOAD_KEY_ALIAS` | key alias, for example `upload` |
| `MMFT_UPLOAD_KEY_PASSWORD` | key password |

### Reviewer access

Google reviewers need a working backend and a way to produce a message. The setup and the fictional test SMS are documented in the dashboard repo's `docs/play-review.md`. The public privacy policy is served by the dashboard at `/privacy.html` and is linked from the app's SMS disclosure.
