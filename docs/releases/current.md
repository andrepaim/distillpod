DistillPod 0.39.2-play.1 fixes an Android Auto launch error that could prevent you from opening the app on the car display.

If no episode is selected, open **Library** to choose one. If your library is empty, add podcasts on your phone first. The car player appears when an episode is selected.

This Google Play update uses version code **66**. Update through your existing Google Play testing track to keep your library and settings. This release has no database, backup, account or permission changes.

**Validation and limits**

- All four launch checks passed on a Galaxy S22 Ultra with Android Auto and the Desktop Head Unit. The test used a separate, non-debuggable build of the corrected code with an empty library.
- An Android 16 emulator confirmed the switch between the prompt and the player when selecting and clearing an episode. Vehicle audio and live voice calls were outside these tests.

[View changes since 0.39.1-alpha.1](https://github.com/andrepaim/distillpod/compare/v0.39.1-alpha.1...v0.39.2-play.1).
