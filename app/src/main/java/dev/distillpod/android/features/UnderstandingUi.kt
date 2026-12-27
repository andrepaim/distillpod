package dev.distillpod.android.features

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.distillpod.android.WebAnswer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.distillpod.android.data.*
import org.json.JSONArray
import org.json.JSONObject
import dev.distillpod.android.ui.theme.Button
import dev.distillpod.android.ui.theme.OutlinedButton
import dev.distillpod.android.ui.theme.TextButton

private fun objects(json: String): List<JSONObject> = runCatching { val a = JSONArray(json); (0 until a.length()).map { a.getJSONObject(it) } }.getOrDefault(emptyList())
@OptIn(ExperimentalLayoutApi::class)
@Composable fun EpisodeUnderstandingTools(vm: AppViewModel, ep: EpisodeEntity) {
    val transcripts by vm.transcripts.collectAsStateWithLifecycle()
    val ready = transcripts.any { it.episodeId == ep.id && it.state == "ready" && it.fingerprint == ep.mediaFingerprint }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Explore this episode", style = MaterialTheme.typography.titleMedium)
        Text(if (ready) "Use the transcript for a summary, chapters and grounded questions." else "Prepare a complete transcript to unlock episode insights and chat.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.open("analysis:${ep.id}") }, enabled = ready) { Text("Summary & chapters") }
            OutlinedButton(onClick = { vm.open("chat:${ep.id}") }, enabled = ready) { Text("Ask episode") }
        }
    }
}

/**
 * The episode page's insight entries as grouped-list rows (proposal 5.2). Both need a complete transcript;
 * the info button explains what is sent to ChatGPT. [EpisodeUnderstandingTools] keeps the button layout
 * for the player.
 */
@Composable internal fun ColumnScope.EpisodeUnderstandingListItems(vm: AppViewModel, ep: EpisodeEntity) {
    val transcripts by vm.transcripts.collectAsStateWithLifecycle()
    val analyses by vm.analyses.collectAsStateWithLifecycle()
    val transcript = transcripts.firstOrNull { it.episodeId == ep.id && it.state == "ready" && it.fingerprint == ep.mediaFingerprint }
    val ready = transcript != null
    val analysis = analyses.firstOrNull { it.episodeId == ep.id }
    var info by rememberSaveable(ep.id) { mutableStateOf(false) }
    val summaryStatus = when {
        !ready -> "Needs a complete transcript"
        analysis?.state in listOf("queued", "running") -> "Generating · ${analysis!!.completedParts} of ${analysis.totalParts.takeIf { it > 0 }?.toString() ?: "…"} parts"
        analysis?.state == "succeeded" && analysis.revision == transcript?.revision -> "Ready"
        else -> "Uses ChatGPT"
    }
    EpisodeToolRow("Summary & chapters", summaryStatus, Icons.Default.AutoAwesome, { vm.open("analysis:${ep.id}") }, enabled = ready,
        trailing = { IconButton(onClick = { info = true }) { Icon(Icons.Outlined.Info, "About Summary & chapters") } })
    EpisodeToolDivider()
    EpisodeToolRow("Ask this episode", if (ready) "Transcript excerpts and web search" else "Needs a complete transcript", Icons.Default.QuestionAnswer,
        { vm.open("chat:${ep.id}") }, enabled = ready)
    if (info) LearnMoreSheet("Summary & chapters", listOf(ANALYSIS_DISCLOSURE,
        "Ask this episode sends your question, recent messages and transcript excerpts to ChatGPT. It may search the web for context. Audio stays on your phone.")) { info = false }
}

@Composable fun AnalysisPage(vm: AppViewModel, ep: EpisodeEntity?) {
    if (ep == null) return
    val analyses by vm.analyses.collectAsStateWithLifecycle()
    val transcripts by vm.transcripts.collectAsStateWithLifecycle()
    val account by vm.graph.account.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val row = analyses.firstOrNull { it.episodeId == ep.id }
    val transcript = transcripts.firstOrNull { it.episodeId == ep.id }
    val current = transcript?.state == "ready" && transcript.fingerprint == ep.mediaFingerprint
    val valid = current && row?.revision == transcript?.revision && row?.state == "succeeded"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(ep.title, style = MaterialTheme.typography.titleLarge)
        InsightsPrivacyLine()
        if (!current) TranscriptTools(vm, ep)
        if (!account.connected) OutlinedButton(onClick = { vm.open("settings:ai") }) { Text("Connect ChatGPT") }
        if (row?.state in listOf("queued", "running")) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("${row!!.completedParts} of ${row.totalParts.takeIf { it > 0 }?.toString() ?: "…"} parts saved")
            OutlinedButton(onClick = { vm.pauseAnalysis(ep.id) }) { Text("Pause analysis") }
        } else if (!valid) {
            InsightsPreview(ep.durationMs)
            Button(onClick = { vm.analyze(ep.id) }, enabled = current && account.connected && "analysis:${ep.id}" !in busy, modifier = Modifier.fillMaxWidth()) { Text(if (row?.revision == transcript?.revision) "Resume analysis" else "Generate insights") }
        }
        row?.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (valid && row != null) {
            Text("Summary", style = MaterialTheme.typography.titleMedium)
            SelectionContainer { Text(row.summary) }
            row.model?.let { Text("Generated with $it · verify important details against the audio.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            ReportResultButton({ analysisReport(row) })
            Text("Chapters", style = MaterialTheme.typography.titleMedium)
            val chapters = objects(row.chaptersJson)
            if (chapters.isEmpty()) Text("No chapter boundaries were identified.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            chapters.forEach { chapter -> TextButton(onClick = { vm.play(ep.id, chapter.getLong("startMs")); vm.open("player") }) { Text("${timestamp(chapter.getLong("startMs"))} · ${chapter.getString("title")}") } }
            HorizontalDivider(); Text("Suggested ads", style = MaterialTheme.typography.titleMedium)
            Text("Review the original audio before approving a range. Skipping uses approved ranges in downloaded audio and preserves the original timeline. Seeking into a range or choosing Undo plays it normally.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val ads = objects(row.adsJson)
            val adChoices by vm.adPreferences.collectAsStateWithLifecycle()
            val adShows by vm.adSkipShows.collectAsStateWithLifecycle()
            val adChoice = adChoices.firstOrNull { it.episodeId == ep.id }
            val showSkips = ep.podcastId in adShows && transcript?.source != "online"
            val localTranscripts by vm.localTranscripts.collectAsStateWithLifecycle()
            val localTranscript = localTranscripts.firstOrNull { it.episodeId == ep.id }
            if (showAdSkipNotice(ep, localTranscript, row, adChoice, showSkips)) {
                Text("Playback skips the checked ranges in this download. Clear a range to hear it.", style = MaterialTheme.typography.bodySmall)
            }
            if (ads.isEmpty()) Text("No explicit ad ranges were identified.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            ads.forEachIndexed { index, ad ->
                Card { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${timestamp(ad.getLong("startMs"))} – ${timestamp(ad.getLong("endMs"))}")
                    Text(ad.getString("reason"), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.play(ep.id, ad.getLong("startMs")); vm.open("player") }) { Text("Listen to range") }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = adSelected(ad, row, adChoice, showSkips), onCheckedChange = { vm.approveAd(ep.id, index, it) }, enabled = transcript?.source != "online"); Text("Approve this range for skipping") }
                } }
            }
            PlayerAdControls(vm, ep, showReview = false)
            if (ep.localFile == null) Text("Download this episode to use verified ad skipping.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable fun EpisodeChatPage(vm: AppViewModel, ep: EpisodeEntity?) {
    if (ep == null) return
    val all by vm.chat.collectAsStateWithLifecycle()
    val transcripts by vm.transcripts.collectAsStateWithLifecycle()
    val account by vm.graph.account.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val draft by vm.chatDraft.collectAsStateWithLifecycle()
    val transcript = transcripts.firstOrNull { it.episodeId == ep.id }
    val ready = transcript?.state == "ready" && transcript.fingerprint == ep.mediaFingerprint
    val messages = all.filter { it.episodeId == ep.id }
    val running = messages.any { it.state in listOf("queued", "running") }
    val list = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.size) }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(ep.title, style = MaterialTheme.typography.titleMedium); Text("ChatGPT receives your question, recent messages and transcript excerpts. It may also search the web. Tap a timestamp to replay the episode or a web citation to open its source.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (!ready) item { TranscriptTools(vm, ep) }
            items(messages, key = { it.id }) { message ->
                val current = message.revision == transcript?.revision && message.fingerprint == ep.mediaFingerprint
                Card(colors = CardDefaults.cardColors(containerColor = if (message.role == "user") MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (message.role == "user") {
                            ReplyHeading("You")
                            SelectionContainer { Text(message.text) }
                        } else {
                            EpisodeReply(message, current, { at -> vm.play(ep.id, at); vm.open("player") }, vm::openLink)
                        }
                        if (message.state in listOf("queued", "running")) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            TextButton(onClick = { vm.pauseReply(message.id) }) { Text("Stop reply") }
                        }
                        if (message.role == "assistant" && (message.state == "succeeded" || message.model != null) && message.text.isNotBlank()) ReportResultButton({ chatReport(message) })
                        if (!current) Text("This message used an older transcript. Episode timestamps are disabled.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        message.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        if (message.role == "assistant" && message.state !in listOf("queued", "running", "succeeded")) TextButton(onClick = { vm.retryReply(message.id) }, enabled = ready && account.connected && !running) { Text("Retry reply") }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!account.connected) TextButton(onClick = { vm.open("settings:ai") }) { Text("Connect ChatGPT to ask questions") }
            OutlinedTextField(draft, vm::chatDraft, label = { Text("Ask about this episode") }, modifier = Modifier.fillMaxWidth(), maxLines = 4, enabled = ready)
            Button(onClick = { vm.ask(ep.id) }, modifier = Modifier.fillMaxWidth(), enabled = ready && account.connected && !running && draft.trim().length >= 2 && "ask:${ep.id}" !in busy) { Text("Send question") }
        }
    }
}

@Composable private fun ReplyHeading(label: String) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
}

@Composable internal fun EpisodeReply(message: MessageEntity, current: Boolean, onPlay: (Long) -> Unit, onLink: (String) -> Unit) {
    val sources = remember(message.sourcesJson) { runCatching { JSONArray(message.sourcesJson) }.getOrDefault(JSONArray()) }
    val web = remember(message) {
        sources.optJSONObject(sources.length() - 1)?.let { runCatching { WebAnswer.read(message.text, it) }.getOrNull() }
    }
    val episode = if (web == null) message.text else message.text.dropLast(WebAnswer.SEPARATOR.length + web.text.length)
    ReplyHeading(if (message.state == "succeeded" || message.model != null) "From the episode" else "Incomplete reply")
    if (episode.isNotBlank()) SelectionContainer { Text(episode) }
    if (current) {
        val times = (0 until sources.length()).map { sources.optLong(it, -1L) }.filter { it >= 0 }.distinct()
        times.forEach { at -> TextButton(onClick = { onPlay(at) }) { Text("Source · ${timestamp(at)}") } }
    }
    if (message.state == "running" && message.model != null) Text("Searching the web…", style = MaterialTheme.typography.bodySmall)
    if (web != null) {
        HorizontalDivider()
        ReplyHeading("From the web")
        val style = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
        val annotated = buildAnnotatedString {
            append(web.text)
            web.links.forEach { link ->
                addLink(LinkAnnotation.Url(link.url, style) { onLink(link.url) }, link.start, link.start + link.label.length)
            }
        }
        SelectionContainer { Text(annotated) }
    }
}
