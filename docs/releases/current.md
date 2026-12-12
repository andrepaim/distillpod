DistillPod 0.39.1-alpha.1 fixes a [ChatGPT sign-in timeout on Android](https://github.com/andrepaim/distillpod/issues/340). On a Galaxy S22 Ultra, the phone could freeze DistillPod while Chrome was waiting for approval. The browser could then time out trying to reach `127.0.0.1`.

DistillPod now keeps the sign-in listener active for up to **2½ minutes**. You may see a **Connecting to ChatGPT** notification. When the browser says **Connection received**, return to DistillPod right away to finish connecting.

If the browser stalls, return to **Settings → ChatGPT**. If the app is still waiting, tap **Cancel sign-in** and try again. After the wait expires you can start a fresh attempt directly.

Install the signed APK over the existing app to keep your data. This update retains the application ID and signing identity and increases the version code to **65**. There are no database, backup, sync, account protocol or permission changes.

**Validation and limits**

- A delayed synthetic Chrome redirect reached a separate test build on a Galaxy S22 Ultra running Android 16 and on an Android 15 emulator. The test used a local approval page. It did not grant access to a real account.
- Automated tests cover late callbacks, timeouts, failed service starts, cancellation and exchange on return. A browser approval alone still does not confirm a connection.
- Other [0.39.0-alpha.1 limitations](https://github.com/andrepaim/distillpod/releases/tag/v0.39.0-alpha.1) still apply, including the limited time to reload a completed sign-in page.

[View changes since 0.39.0-alpha.1](https://github.com/andrepaim/distillpod/compare/v0.39.0-alpha.1...v0.39.1-alpha.1).
