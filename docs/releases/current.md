DistillPod 0.41.0-alpha.1 lets you skip detected ads for an entire show. Automatic preparation also continues when a publisher's transcript ends before the audio.

- In **Show preparation**, turn on **Always skip detected ads** to skip new suggestions in downloaded episodes. This setting is off by default and works independently of automatic preparation. It stays on this device.
- To hear a range, clear it on the insights page or use **Undo** after a skip. To turn skipping off for one episode, use **Skip marked ads** in the player. Your episode choice takes priority. For analyses saved before this update, only approved ranges are skipped because older versions recorded untouched and excluded ranges the same way.
- If a publisher's transcript ends early, automatic preparation keeps it readable while transcribing the audio on your device. Once the full transcript is ready, preparation continues with the summary, chapters and ad markers. You may need to download a transcription model first.

**Updating**

Install build 68 over your existing personal alpha. It keeps the application ID and signing certificate. No database migration, backup format change or new permission is required. If you installed through Google Play, stay on that update channel.

**Validation and limits**

Unit tests covered older ad selections, episode overrides and incomplete transcripts. Both Android emulator suites passed on the feature branch. In-place upgrades on a physical phone were not tested. Ad detection can make mistakes. Skipping leaves your audio file unchanged.

[Changes since the previous APK](https://github.com/andrepaim/distillpod/compare/v0.40.0-alpha.1...v0.41.0-alpha.1)
