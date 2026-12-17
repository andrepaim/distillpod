# Getting started

DistillPod is a podcast player whose AI features run on your own ChatGPT account. Follow a show, [connect ChatGPT](#connect-chatgpt), then tap **Distill last 60 seconds** while listening to save a moment and get a takeaway. AI requests use your ChatGPT plan's allowance; only the optional voice preview needs a separate OpenAI API key. Playback and on-phone transcription work without ChatGPT.

Install the APK attached to a [GitHub release](https://github.com/andrepaim/distillpod/releases). Android 10 or later is required. A newer compatible release installs over the current app; keep the application installed to retain its private data. DistillPod checks for a newer release once a day and notifies you; **Settings → About DistillPod** shows it with a **Download APK** link, a **Check now** button and the switch to turn checks off. See [the update check](android/app-updates.md).

This guide follows `main`, which can be ahead of the downloadable APK. Check the release notes and [implementation status](android/implementation-status.md) for feature availability in your build.

Watch the [headphone-capture demo](demos/headphone-capture.mp4) or the
[on-screen distillation demo](demos/distillation.mp4). Both use synthetic content;
[transcripts and recording details](demos/README.md) describe the examples.

## First launch

Welcome shows an example of a saved passage and the takeaway ChatGPT can generate from it. Choose **Connect ChatGPT** to set up takeaways and episode questions, or **Find my first podcast** to start listening immediately. Playback, on-device transcription and Google library sync each work with ChatGPT disconnected.

Moving to another phone? Choose **Bring back my library**. **Sync & backups** opens the Google sync and backup options available in your build. Connecting an existing managed backup file enables future daily writes. Choose a dated snapshot and review it before merging. **Import OPML** brings over subscriptions from another podcast app.

**Skip setup** opens Library. Under **Latest**, the setup card links to listening, local transcripts, ChatGPT and sync. You can dismiss it and reopen the guide in **Settings → About DistillPod → Setup guide**. Existing installations go directly to the app after updating.

## Connect ChatGPT

Start in **Settings → ChatGPT → Continue with ChatGPT**. The connection powers DistillPod's quotes and insights, episode summaries and chapters, episode chat, saved-idea explanations and interest-based podcast suggestions. Account/model eligibility and plan limits apply; requests use your ChatGPT plan allowance.

Complete browser sign-in within 2½ minutes. DistillPod runs a short foreground service while it waits for the browser and may show a **Connecting to ChatGPT** notification. When the browser says **Connection received**, return to DistillPod right away and check for **Connected**. A provider email alone does not establish that the app finished connecting.

If the browser stalls, return to **Settings → ChatGPT**. If the app is still waiting, choose **Cancel sign-in**, then start again. Once the wait expires, start a fresh attempt directly. A retry can use more allowance. Playback, local transcription and source-moment capture also work without the connection.

Once connected, **Settings → ChatGPT** lists the models your account offers; the selected one is what AI requests use. Your choice syncs with your other devices and backups. If the saved model isn't offered here (it was retired, your plan changed, or it came from another device), AI keeps working with the first available model, and Settings names the unavailable model and the one in use. Pick a model to change it; DistillPod doesn't replace your saved choice on its own.

## Follow your shows

Search also finds what is already yours: as you type, it lists matching followed shows, library episodes, transcript passages and saved moments, all searched on the phone. Tap a transcript passage to open the transcript at that point. To find a new show, tap **Search the podcast directory** or the keyboard's search key, preview the artwork and publisher, then Follow. Search uses Apple’s iTunes podcast directory, so a show might require its public RSS address instead. Add RSS feed accepts that address directly. Settings also imports OPML subscription lists.

A subscription fetches feed metadata and episode listings. Download audio explicitly from an episode when you want offline playback. Search history is local and can be cleared.

## Listen

The library offers Continue listening, followed shows and recent episodes. The **Your shows** row puts shows pinned in the show gallery first. Within the pinned and the other shows, shows that the gallery's **Audio** filter lists, including mixed audio and video shows, come before video-only ones, then the show with the newest episode first; shows without a dated episode follow. A refresh moves a show only when it brings a newer episode. **Latest** lists episodes from the shows you follow; after you unfollow a show, its downloaded episodes stay under **Downloaded** and its unfinished ones under **In progress**, and following it again returns its episodes to Latest. The show gallery lists followed shows alphabetically and offers local search. Saved and transcript screens also offer text search. Use Play next or Add to queue to choose what comes next. The mini-player opens the full player and queue. In the full player, the speed pill opens speed, skip silence and volume boost; the moon opens the sleep timer; and the handle at the bottom opens Up next, Transcript and Insights. Episode details, the show and the queue are also in its **⋮** menu. In the queue, each episode's **Queue actions** menu moves it up or down or removes it; TalkBack offers the same actions on the row. The player rewinds 10 seconds and advances 30 seconds; speed has quick choices of 1×, 1.25×, 1.5× and 2×, and − / + steps of 0.1× from 0.5× to 3×. **Keep this speed for** a show remembers its own speed: its episodes start at that speed, and changes made while it plays update it; other shows use the last speed chosen for a show without its own. **Skip silence** shortens pauses, and **Volume boost** raises quiet shows by about 6 dB (if a phone cannot provide the effect, the player says so and playback continues normally). These choices are stored on this device only; they are not part of backups or sync. **Sleep timer** on the full player pauses after 5, 10, 15, 30, 45 or 60 minutes of playing time, or at the end of the current episode instead of starting the next one. The volume fades out over the last 15 seconds; a manual pause freezes the countdown, and it is cancelled if the queue ends first. The player shows the remaining time, **+5 min** and **Cancel**. The timer keeps running with the screen locked or the app closed, but not if Android stops playback or DistillPod; it is not offered in Android Auto or the media notification. Playback can continue with the screen locked; Android media controls offer transport actions. Your position is saved when you pause, seek, change or remove an episode and when playback stops, and about every 10 seconds while playing; if Android ends DistillPod during playback, it resumes at most about 10 seconds earlier.

Downloaded episodes can play without a network connection. Streaming requires access to the publisher's audio host. Listen from the original source timeline; reviewed ad ranges are optional, and seeking into a range lets you hear it normally.

Continue listening shows the episode loaded in the player, the same one as the mini-player; with nothing loaded, it offers your most recently played unfinished episode. Each episode row's **⋮** menu holds Play next, Add to queue, Download (or Pause download) and Mark played; an episode page offers the same actions under Play, before its description. Links in the show notes, and web addresses written in them, appear underlined in the accent colour under **About** and open in your browser; the first feed refresh after updating to a version that keeps them downloads each feed again so earlier episodes gain their links. If a followed show's feed cannot refresh, the library names the show with the reason (no connection, an HTTP error from the feed server or an unreadable feed) and offers **Retry**, **Open show** and **Unsubscribe**; a show page shows only its own refresh error. Swipe the library's warning to the right to dismiss it (TalkBack offers **Dismiss warning**). This only hides the warning: the shows stay followed, saved episodes are kept and refreshes continue. The warning stays hidden while those shows keep failing, including failed retries. It comes back if another show fails, listing only that show, or if a dismissed show refreshes successfully and later fails again. Each show page keeps showing its own error. **Distill last 60 seconds** becomes available once some of the episode has played.

| Library | Full player |
| --- | --- |
| ![Synthetic library with Continue listening](demos/library.png) | ![Player with playback controls and the Distill action](demos/player.png) |

## Prepare a transcript

Transcript preparation starts automatically when you play an episode, including playback from system controls and automatic queue advancement. **Settings → Transcript preparation → Transcribe when playing** defaults to on, including after an upgrade. Turn it off to stop new automatic requests; existing jobs continue until you use **Pause transcript**. Turning it on during playback prepares the current episode. The setting stays on this device.

Publisher transcripts are used when suitable. Optionally enable **Settings → Transcript preparation → Look for existing online transcripts** to search PodcastTranscript.ai for an existing transcript of a public show before Whisper. Lookup sends the episode title, requires a directory follow or explicit public-source approval, and never uploads audio or starts cloud transcription. If lookup is disabled, unavailable or finds no suitable match, choose Tiny or Base in Settings and download the model. Model downloads remain explicit; preparation waits for the model and resumes after its download. A waiting transcript with nothing transcribed yet uses the selected model as soon as that model is ready: after its download, when you select an already downloaded model, when you press Play, or from **Prepare with <model>** on the episode page. A waiting transcript that already has saved chunks keeps the model it started with; the episode page offers **Download <model>** for it or **Start over with <selected model>**, which asks first. You can also prepare a transcript manually from the episode's tools. Local processing shows its current phase and progress, and completed chunks remain available after pause/resume. Longer recordings take time and use battery; model and language choices affect performance.

Playback reuses completed transcripts and existing jobs. Explicitly paused, failed and partial transcripts retain their manual resume controls. **Resume transcript** continues with the model and language the transcript started with and keeps its saved chunks; a new model or language applies to new transcripts. Changing the selected model or language does not regenerate existing text when you press Play; use **Transcribe locally again** for that. It asks for confirmation, and the current transcript stays readable and searchable until the new one is ready, which then replaces it. Saved moments wait for the new transcript, and a summary based on the old text is marked outdated when it is replaced. Updated audio can start a new transcript revision. Stopping playback does not stop transcription.

Automatic language detection, English and Português are available. A partial transcript is identified as partial rather than treated as complete. Online transcripts support reading and episode understanding; saved moments and automatic ad skipping still require publisher or local timing. **Transcribe locally again** bypasses online lookup. See [lookup design and limitations](android/online-transcripts.md).

Audio and model downloads default to Wi-Fi/unmetered networks. In **Settings → Downloads & storage**, adjust the download policy if needed. Checking feeds for new episodes is not limited by this setting and also runs on mobile data. If **Settings → Transcript preparation → Only transcribe while charging** is enabled, connect power to let new transcription chunks run.

## Understand an episode

Once the complete transcript is ready, open **Summary & chapters** to generate an overview and jump to chapter timestamps, or open **Ask this episode**. Ask “What did the speaker say about sleep?” and tap a **Source** timestamp under **From the episode** to hear the passage. For “Does recent research support that claim?”, ChatGPT can run a separate search and show **From the web** with links beside the findings. Search uses an extra ChatGPT request and depends on the model and account. If search fails, you can still read the episode answer and use **Retry reply** to try the question again.

For summaries and chapters, generation continues when you leave the screen or the app. The **Generating summary & chapters** notification includes **Pause**. Completed parts are saved: if Android interrupts the work, it continues from them on its own. After **Pause**, or if Android closed DistillPod during generation, use **Resume analysis**.

## Ask while listening

The 0.16.0 personal-alpha distribution includes the voice preview. Save an OpenAI project API key in **Settings → Voice**, prepare a publisher/local transcript covering the current position, and use **Ask about this** in the player. Grant microphone access, wait for the tone, then ask. The sheet shows a live input waveform and a bounded answer transcript. Normal completion returns to the same podcast when playback has not changed. **View last answer** reopens the latest response without a new request. Voice uses your API key's allowance, separately from the connected ChatGPT account.

For headphones, enable **Next track → Ask about the podcast** under **Playback & headphones**, grant microphone/notification access, and start playback with the app open. Wait for **Headphone voice ready** before locking the phone. Expand **Headphone setup** for gesture and route requirements. Supported Android Auto hosts use the usual DistillPod launcher entry; reconnect after updating and look for native **Ask**. See [voice setup and limitations](android/voice-mode.md) and [headphone voice](android/headphone-voice.md).

## Keep a moment

While listening, tap **Distill** in the full player; it saves the last 60 seconds. DistillPod records that original source window immediately. Open Saved to revisit the excerpt and replay it. Each moment page leads with its episode and passage time, then **Replay**, **Share** and **Copy**; less frequent actions, including deletion, are under **More actions**. Source preparation or AI failure retains the capture for review and retry.

With ChatGPT connected and the source transcript ready, DistillPod can generate a quote and concise insight for the saved moment. Source review may be required before generation. Choose **Explain this idea** from the moment’s **More actions** menu to explore the excerpt further through an explanation, practical reflection and questions to investigate. Explanations use the transcript; they do not search the web.

If an AI result is wrong or inappropriate, use **Report this result**: in the moment's **More actions** menu, a post's **⋮** menu, or under episode insights, each episode chat answer, an explanation, a suggested show and the voice preview's last answer. DistillPod shows the exact email first, lets you remove the result text, and then opens your own email app; nothing is sent until you send it there. See [privacy](privacy.md#reporting-an-ai-result).

To capture from headphones, enable **Settings → Playback & headphones → Previous track → Save moment** (off by default). In the Soundcore app, assign your Liberty 4 NC gesture, such as triple tap, to **Previous track**, if available. While DistillPod handles playback, that button command saves the preceding minute without skipping. Other gestures or accessories sending the same button command will also distill. Turning the option off restores the usual previous-track action; single-earbud controls may need separate setup.

A pen-scribble sound confirms a new saved moment, independently of later insight generation. Adjust **Moment saved sound** on the same settings page; it uses media volume. See [headphone setup, design and validation limits](android/headphone-distill.md). Actual Liberty 4 NC gesture and Bluetooth routing still require physical-device validation.

The completed takeaway may have no quote when the source does not support a
standalone quotation. **Improve this distill** (under **More actions**) keeps the current result while
preparing a replacement; **Previous versions** can restore an earlier result.
If more context is needed, use the offered context/transcription retry instead
of repeatedly capturing the same instant. See [contextual distills](android/contextual-distills.md).

| Headphone setup | Example finished moment |
| --- | --- |
| ![Playback and headphone capture settings](demos/headphone-settings.png) | ![Takeaway, supporting quote and replay controls using demo text](demos/distill-result.png) |

### Home-screen widget

Add the DistillPod **Now playing** widget from your launcher's widget list. It shows the current episode and show (the same titles as the media notification), a play/pause button and **Distill last 60 seconds**, which saves the moment exactly like the notification or Android Auto button. Distill is dimmed while nothing is loaded or playback is paused at 0:00, and a short message confirms the save or explains why it could not happen. Tap the titles to open the full player. The widget updates only when playback changes, never on a timer; it is not offered on the lock screen. If Android has closed DistillPod, the widget may show the last episode until you tap it: taps always act on the current playback state.

## Sync supported library data

In a configured build, open **Settings → Sync → Connect Google & sync library**. Review existing feeds, approve only public sources, then choose the Google account for this library. Google sign-in is separate from ChatGPT and from the Drive file picker. An unconfigured source/debug build says “Cloud sync is unavailable in this build” and offers automatic backup only.

Approved subscriptions, listening progress, played status and saved moments synchronize. **Sync queue & preferences** additionally shares queue order and transcription model/language/AI-model choices. Full transcripts, analyses, episode chat, explanations and posts do not sync; automatic backup keeps them. Downloads, models and credentials stay on each device.

Update every installation before enabling contextual-moment sync's account
protocol upgrade. Until then, new-format moments can remain pending while other
supported changes sync. [Protocol compatibility](android/subscription-sync.md#contextual-moments-and-protocol-3)
explains the explicit upgrade and older-client behavior.

Use the same Google account on another installation. Offline changes wait for reconnection; conflicts offer **Keep this phone’s choice** or **Use the cloud choice**. Pause or sign out to stop sync while keeping the local library. The library remains bound to its original account; account switching and complete account erasure are not implemented. Sync propagates changes and deletions, so keep independent backups. See the [sync guide](android/subscription-sync.md).

## Back up or move devices

**Settings → Sync → Set up automatic backup** connects a Drive document once, with a suggested filename. DistillPod then adds a dated snapshot to it each day when the library changed and the phone is online; **Back up now** saves immediately. **Restore from a backup** opens Backups & restore, where Restore a backup shows dated snapshots in the app. Reconnect that file once after reinstalling or on another phone. Import older backup supports standalone JSON files and shows all file types. Restore previews and safely merges data, keeping existing local records. See the [Drive backup guide](android/drive-backup.md) for retention, privacy and recovery.

Credentials, downloaded audio, model binaries and private device file paths are excluded. Reconnect the account and re-download audio/models on a destination installation. OPML transfers subscriptions only.

To report a listening problem, enable **Settings → Diagnostics → Share diagnostics** before reproducing it. Afterward, use **Copy diagnostic reference** and include the approximate time, action tried, expected result and what happened. Reports upload when connected, including mobile data; **Send test diagnostic** verifies the path with a harmless handled error. See [cloud diagnostics](android/cloud-diagnostics.md) for privacy and delivery limits.

Developer checks are diagnostics for deliberate testing. They are not needed for normal listening, and fixture suites belong on an isolated emulator.

## Create a social post

Open a prepared saved moment, open **More actions** and tap **Create post**. Generation starts immediately through the connected ChatGPT account; there is nothing to choose first. While it runs, the screen shows “Writing your post…”. You can leave and come back, or cancel.

The result is a card image with a short caption beneath it, written in the language of the excerpt. Swipe the card to switch style: **Quote** (the speaker's exact words), **Big idea** (the idea as a headline) or **Takeaways** (three numbered points). Tap the swatches under the card to switch look: **Cover** uses colours from the podcast artwork, **Ember** is dark with amber, **Signal** is solid amber. Cover is offered only when the show has usable artwork. The post remembers the style and look you leave it on, and switching never makes an AI request.

**Share** sends the card as a 1080×1350 image with the caption, and also copies the caption to the clipboard, because many image-sharing apps drop the text; paste it in the app you choose. The caption ends with the show and episode, the public episode link when available, and a few hashtags. The **⋮** menu offers **Copy caption**, **Save image**, **Share as Story (9:16)**, **Edit caption**, **Undo last change** (when available), **Report this result** and **Delete post**. **Change** takes one instruction in your own words and rewrites the card and caption, keeping the chosen style and look; **Undo last change** brings back the previous version.

Find posts through **Saved → Posts**, even after deleting the original moment. A post stores its words, chosen style and look, the source excerpt and a small cover thumbnail; the card itself is drawn on the phone each time it is shown or shared. Posts and their covers stay on the phone and are included in library backups; library sync does not upload them. Reopening or sharing a post does not regenerate it. Posts made with the earlier **Quote & discussion** and **Infographic** formats stay readable and shareable as stored, but have no **Change**; retrying a failed one produces a card. See the [share-card design](android/social-share-cards.md) for details.

## When something needs attention

Use [Troubleshooting](troubleshooting.md) for transcript waiting states, a saved
moment without a takeaway, headphone controls, sync conflicts, backups and APK
updates. The [documentation index](README.md) links the complete current guides
and distinguishes them from historical validation reports.
