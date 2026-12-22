DistillPod 0.40.0-alpha.1 opens your Library without a warning about earlier refresh failures. You can keep browsing and playing downloaded episodes while the app checks for new ones.

- Pull down to refresh or choose **Refresh feeds**. If you're offline, a brief message confirms that the app will try again when connected. Temporary feed errors get two quiet retries when appropriate. If a feed still fails, open that show for details and **Retry**.
- **Ask this episode** can now look up outside context and fact checks. Episode timestamps and web citations appear separately. ChatGPT may send search terms to search providers. Ask for an episode-only answer to stick to the transcript.
- Android Auto now recognizes supported signed hosts and offers **Library** when no episode is selected.

**Updating**

Install this signed APK over your existing personal alpha. Build 67 keeps the same application ID and signing certificate. No database migration, backup format change or new permission is required. If you installed through Google Play, stay on that update channel.

**Validation and limits**

Refresh checks cover offline requests, recovery, saved episodes and the show retry action. Android controls when queued work runs after reconnection. Physical network switching and in-place installation on a phone were not tested for this release.

[Changes since the previous APK](https://github.com/andrepaim/distillpod/compare/v0.39.1-alpha.1...v0.40.0-alpha.1)
