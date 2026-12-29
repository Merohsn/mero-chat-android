# Mero Chat for Android

An Android companion client for WhatsApp, built by Amr Hassan.

Mero Chat links to an existing WhatsApp account as a companion device, the same way the
web client or the desktop app does. It does not replace the phone app: the official app
still holds the number, and it can unlink this device at any time.

**Unofficial.** Mero Chat is not affiliated with, endorsed by, or connected to WhatsApp LLC
or Meta Platforms, Inc. Linking a number to an unofficial client can get that number
banned. Use it on a number you can afford to lose.

## What it is built on

- [Wupp](https://github.com/hanzalaramz/Wupp) (GPL-3.0-or-later): the Android app this is a
  fork of, and the JNI bridge in `rustbridge/`.
- [whatsapp-rust](https://github.com/oxidezap/whatsapp-rust) (MIT): the protocol engine, used
  through its mobile companion path.

## Licence

GPL-3.0-or-later. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md). If you share a build of
Mero Chat, the modified source has to be available under the same licence, which is what this
repository is for. The Mero Chat name and icon are Amr Hassan's and are not covered by the
licence.

## Building

The app is built on GitHub's runners; `.github/workflows/android.yml` builds the Rust bridge
for `arm64-v8a` and `x86_64`, then the release APK.

Locally the same steps apply:

```bash
bash rustbridge/build-android.sh   # needs the Android NDK, Rust and the aarch64 target
gradle assembleRelease
```

Signing keys are not in this repository; CI reads them from repository secrets.
