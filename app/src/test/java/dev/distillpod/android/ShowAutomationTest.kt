package dev.distillpod.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.distillpod.android.data.*
import dev.distillpod.android.work.DOWNLOAD_BLOCKED_MESSAGE
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShowAutomationTest {
    private fun fixture(block: suspend (AppDatabase, MockWebServer, PodcastRepository) -> Unit) = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try { MockWebServer().use { server ->
            db.library().putPodcast(PodcastEntity("p", server.url("/rss").toString(), "Show"))
            block(db, server, PodcastRepository(db, OkHttpClient()))
        } } finally { db.close() }
    }
    private fun feed(vararg ids: String) = MockResponse().setBody("""<rss version="2.0"><channel><title>Show</title>${ids.joinToString("") {
        "<item><guid>$it</guid><title>$it</title><enclosure url=\"https://example.test/$it.mp3\" type=\"audio/mpeg\" length=\"100\"/></item>"
    }}</channel></rss>""")

    @Test fun `activation establishes baseline then discovers each future episode once`() = fixture { db, server, repo ->
        db.automation().putShow(ShowAutomationEntity("p", 1000))
        server.enqueue(feed("old")); repo.refresh("p")
        assertTrue(db.automation().show("p")!!.initialized)
        assertTrue(db.automation().jobs().isEmpty())
        server.enqueue(feed("old", "new")); repo.refresh("p")
        val job = db.automation().jobs().single()
        assertEquals("new", db.library().episode(job.episodeId)!!.guid)
        db.automation().putJob(job.copy(stage = "ready"))
        server.enqueue(feed("old", "new")); repo.refresh("p")
        assertEquals("ready", db.automation().jobs().single().stage)
        db.automation().disable("p"); db.automation().deleteJobs("p")
        server.enqueue(feed("old", "new", "disabled")); repo.refresh("p")
        assertTrue(db.automation().jobs().isEmpty())
        db.automation().putShow(ShowAutomationEntity("p", 2000))
        server.enqueue(feed("old", "new", "disabled")); repo.refresh("p")
        assertTrue(db.automation().jobs().isEmpty())
    }
    @Test fun `failed initial refresh does not admit backlog and 304 can initialize cached baseline`() = fixture { db, server, repo ->
        db.automation().putShow(ShowAutomationEntity("p", 1000))
        repeat(3) { server.enqueue(MockResponse().setResponseCode(503)) }
        assertTrue(runCatching { repo.refresh("p") }.isFailure)
        assertFalse(db.automation().show("p")!!.initialized)
        server.enqueue(feed("backlog")); repo.refresh("p")
        assertTrue(db.automation().jobs().isEmpty())
        db.automation().putShow(ShowAutomationEntity("p", 2000))
        server.enqueue(MockResponse().setResponseCode(304)); repo.refresh("p")
        assertTrue(db.automation().show("p")!!.initialized)
        server.enqueue(feed("backlog", "future")); repo.refresh("p")
        assertEquals(1, db.automation().jobs().size)
    }
    @Test fun `player eligibility rejects incomplete online and stale analysis`() {
        val ep = EpisodeEntity("e", "p", "g", "Episode", "https://example.test/a", localFile = "/audio", mediaFingerprint = "f")
        val transcript = TranscriptEntity("e", "r", "f", "tiny", "en", state = "ready")
        val analysis = AnalysisEntity("e", "r", state = "succeeded")
        assertTrue(canSkipMarkedAds(ep, transcript, analysis))
        assertFalse(canSkipMarkedAds(ep.copy(localFile = null), transcript, analysis))
        assertFalse(canSkipMarkedAds(ep, transcript.copy(state = "partial"), analysis))
        assertFalse(canSkipMarkedAds(ep, transcript.copy(source = "online"), analysis))
        assertFalse(canSkipMarkedAds(ep.copy(mediaFingerprint = "changed"), transcript, analysis))
        assertFalse(canSkipMarkedAds(ep, transcript, analysis.copy(revision = "old")))
        assertFalse(canSkipMarkedAds(ep, transcript, analysis.copy(state = "running")))
    }
    @Test fun `pipeline resumes from persisted stages without repeating completed work`() = fixture { db, _, _ ->
        val file = java.io.File.createTempFile("episode", ".mp3")
        try {
            val ep = EpisodeEntity("e", "p", "g", "Episode", "https://example.test/audio", mediaFingerprint = "f")
            db.library().putEpisode(ep)
            db.automation().putShow(ShowAutomationEntity("p", 0, true))
            db.automation().insertJob(EpisodeAutomationEntity("e", "p"))
            val actions = mutableListOf<String>()
            var connected = false
            fun processor() = AutomationProcessor(db, { connected }, { id ->
                actions.add("download")
                db.library().putEpisode(ep.copy(downloadState = "queued"))
            }, { id ->
                actions.add("transcribe")
                db.library().putTranscript(TranscriptEntity(id, "r", "f", "tiny", "en"))
            }, { id ->
                actions.add("analyze")
                db.library().putAnalysis(AnalysisEntity(id, "r"))
            })
            processor().advance(); processor().advance()
            assertEquals(listOf("download"), actions)
            db.library().putEpisode(ep.copy(localFile = file.path, downloadState = "downloaded"))
            processor().advance(); processor().advance()
            assertEquals(listOf("download", "transcribe"), actions)
            val transcript = db.library().transcript("e")!!
            db.library().putTranscript(transcript.copy(state = "paused"))
            processor().advance()
            assertEquals(2, actions.size)
            db.library().putTranscript(transcript.copy(state = "ready"))
            processor().advance()
            assertEquals("waiting_auth", db.automation().jobs().single().stage)
            connected = true
            processor().advance(); processor().advance()
            assertEquals(listOf("download", "transcribe", "analyze"), actions)
            db.library().putAnalysis(db.library().analysis("e")!!.copy(state = "succeeded"))
            processor().advance(); processor().advance()
            assertEquals("ready", db.automation().jobs().single().stage)
            assertEquals(3, actions.size)
        } finally { file.delete() }
    }
    @Test fun `disabled or unfollowed shows do not advance pending work`() = fixture { db, _, _ ->
        db.library().putEpisode(EpisodeEntity("e", "p", "g", "Episode", "https://example.test/a"))
        db.automation().insertJob(EpisodeAutomationEntity("e", "p"))
        val processor = AutomationProcessor(db, { true }, { error("Unexpected download") }, { error("Unexpected transcript") }, { error("Unexpected analysis") })
        processor.advance()
        db.automation().putShow(ShowAutomationEntity("p", 0, true))
        db.library().putPodcast(db.library().podcast("p")!!.copy(subscribed = false))
        processor.advance()
        assertEquals("queued", db.automation().jobs().single().stage)
    }

    @Test fun `episode ad opt-in preserves review exclusions and cannot enable stale ranges`() = fixture { db, _, _ ->
        db.library().putEpisode(EpisodeEntity("e", "p", "g", "Episode", "https://example.test/a", localFile = "/audio", mediaFingerprint = "f"))
        db.library().putTranscript(TranscriptEntity("e", "r", "f", "tiny", "en", state = "ready"))
        db.library().putAnalysis(AnalysisEntity("e", "r", state = "succeeded", adsJson = """[{"startMs":1000,"endMs":5000,"approved":false,"reviewed":false}]"""))
        setEpisodeAdSkipping(db, "e", true)
        assertTrue(db.automation().ad("e")!!.enabled)
        assertTrue(org.json.JSONArray(db.library().analysis("e")!!.adsJson).getJSONObject(0).getBoolean("approved"))
        db.library().putAnalysis(db.library().analysis("e")!!.copy(adsJson = """[{"startMs":1000,"endMs":5000,"approved":false,"reviewed":true}]"""))
        setEpisodeAdSkipping(db, "e", false); setEpisodeAdSkipping(db, "e", true)
        assertFalse(org.json.JSONArray(db.library().analysis("e")!!.adsJson).getJSONObject(0).getBoolean("approved"))
        assertNull(db.automation().ad("another-episode"))
        val newAnalysis = db.library().analysis("e")!!.copy(attempt = "new-analysis")
        db.library().putAnalysis(newAnalysis)
        assertNotEquals(adSelectionRevision(newAnalysis), db.automation().ad("e")!!.revision)
        db.library().putTranscript(db.library().transcript("e")!!.copy(revision = "new"))
        assertTrue(runCatching { setEpisodeAdSkipping(db, "e", true) }.isFailure)
    }
    @Test fun `old dated episodes newly added to a feed do not trigger automatic processing`() = fixture { db, server, repo ->
        db.automation().putShow(ShowAutomationEntity("p", System.currentTimeMillis(), true))
        server.enqueue(MockResponse().setBody("""<rss version="2.0"><channel><title>Show</title><item><guid>archive</guid><title>Archive</title><pubDate>Mon, 01 Jan 2024 00:00:00 GMT</pubDate><enclosure url="https://example.test/archive.mp3" type="audio/mpeg" length="100"/></item></channel></rss>"""))
        repo.refresh("p")
        assertEquals(1, db.library().episodesForPodcast("p").size)
        assertTrue(db.automation().jobs().isEmpty())
    }

    @Test fun `automatic discovery preserves a manual pause until explicit retry`() = fixture { db, _, _ ->
        val ep = EpisodeEntity("e", "p", "g", "Episode", "https://example.test/a", downloadState = "paused")
        db.library().putEpisode(ep)
        db.automation().putShow(ShowAutomationEntity("p", 0, true))
        db.automation().insertJob(EpisodeAutomationEntity("e", "p"))
        var downloads = 0
        val processor = AutomationProcessor(db, { true }, { downloads++ }, {}, {})
        processor.advance()
        assertEquals(0, downloads)
        db.automation().putJob(EpisodeAutomationEntity("e", "p", "retry"))
        processor.advance()
        assertEquals(1, downloads)
    }

    @Test fun `a publisher transcript that ends early continues with local text to a finished analysis`() = fixture { db, _, _ ->
        val file = java.io.File.createTempFile("episode", ".mp3")
        try {
            db.automation().putShow(ShowAutomationEntity("p", 0, true))
            db.library().putEpisode(EpisodeEntity("e", "p", "g", "Episode", "https://example.test/a", localFile = file.path, downloadState = "downloaded", mediaFingerprint = "f"))
            // Inserted ads make the audio longer than the publisher's text; an earlier version left this job blocked.
            db.library().putTranscript(TranscriptEntity("e", "publisher", "f", "publisher", "en", source = "publisher", state = "partial"))
            db.automation().insertJob(EpisodeAutomationEntity("e", "p", "blocked"))
            val actions = mutableListOf<String>()
            val processor = AutomationProcessor(db, { true }, { error("Unexpected download") }, { id ->
                actions += "transcribe"
                db.library().putTranscript(TranscriptEntity(id, "local", "f", "tiny", "en", state = "queued"))
            }, { id ->
                actions += "analyze"
                db.library().putAnalysis(AnalysisEntity(id, "local", state = "succeeded"))
            })
            processor.advance(); processor.advance()
            assertEquals(listOf("transcribe"), actions)
            assertEquals("transcribing", db.stage("e"))
            // A failed local transcription still waits for the user.
            val local = db.library().transcript("e")!!
            db.library().putTranscript(local.copy(state = "failed"))
            processor.advance()
            assertEquals(listOf("transcribe"), actions)
            assertEquals("blocked", db.stage("e"))
            db.library().putTranscript(local.copy(state = "ready"))
            processor.advance()
            assertEquals(listOf("transcribe", "analyze"), actions)
            assertEquals("ready", db.stage("e"))
        } finally { file.delete() }
    }

    private val adSource = AdSourceRow("e", "p", "/audio", "f", 60_000)
    private val adTranscript = TranscriptEntity("e", "r", "f", "tiny", "en", state = "ready")
    private val adAnalysis = AnalysisEntity("e", "r", state = "succeeded", attempt = "1", adsJson =
        """[{"startMs":1000,"endMs":5000,"approved":false,"reviewed":false},{"startMs":20000,"endMs":30000,"approved":false,"reviewed":false}]""")
    private fun ranges(analysis: AnalysisEntity = adAnalysis, choice: EpisodeAdPreferenceEntity? = null, show: Boolean = false, global: Boolean = false,
        transcript: TranscriptEntity? = adTranscript) = adRangesToSkip(adSource, transcript, analysis, choice, show, global)?.map { it.startMs }

    private val legacyAnalysis = adAnalysis.copy(adsJson =
        """[{"startMs":1000,"endMs":5000,"approved":false},{"startMs":20000,"endMs":30000,"approved":true}]""")

    @Test fun `show skipping keeps legacy approvals and leaves unchecked ranges alone`() {
        assertEquals(listOf(20000L), ranges(legacyAnalysis, show = true))
        assertEquals(listOf(20000L), ranges(legacyAnalysis, global = true))
        val unchecked = legacyAnalysis.copy(adsJson = """[{"startMs":1000,"endMs":5000,"approved":false}]""")
        assertEquals(emptyList<Long>(), ranges(unchecked, show = true))
    }

    @Test fun `episode toggles do not turn legacy exclusions into approvals`() = fixture { db, _, _ ->
        db.library().putEpisode(EpisodeEntity("e", "p", "g", "Episode", "https://example.test/a", localFile = "/audio", mediaFingerprint = "f"))
        db.library().putTranscript(adTranscript)
        db.library().putAnalysis(legacyAnalysis)
        setEpisodeAdSkipping(db, "e", false, showSkips = true)
        setEpisodeAdSkipping(db, "e", true, showSkips = true)
        assertEquals(listOf(20000L), ranges(db.library().analysis("e")!!, db.automation().ad("e"), show = true))
    }

    @Test fun `insights only describes active show skipping for playable ranges`() {
        val file = java.io.File.createTempFile("episode", ".mp3")
        try {
            val ep = EpisodeEntity("e", "p", "g", "Episode", "https://example.test/a", localFile = file.path,
                mediaFingerprint = "f", durationMs = 60_000)
            fun notice(transcript: TranscriptEntity? = adTranscript, choice: EpisodeAdPreferenceEntity? = null,
                analysis: AnalysisEntity = adAnalysis, show: Boolean = true) =
                showAdSkipNotice(ep, transcript, analysis, choice, show)
            assertTrue(notice())
            assertFalse(notice(show = false))
            assertFalse(notice(choice = EpisodeAdPreferenceEntity("e", adSelectionRevision(adAnalysis), false)))
            assertFalse(notice(adTranscript.copy(source = "online")))
            assertFalse(notice(adTranscript.copy(revision = "other")))
            assertFalse(notice(null))
            assertFalse(notice(analysis = adAnalysis.copy(adsJson = "[]")))
            assertFalse(notice(analysis = adAnalysis.copy(adsJson = """[{"startMs":1000,"endMs":5000,"approved":false,"reviewed":true}]""")))
            file.delete()
            assertFalse(notice())
        } finally { file.delete() }
    }

    @Test fun `a show that always skips ads skips unreviewed ranges and turning it off restores them`() {
        assertNull(ranges())
        assertEquals(emptyList<Long>(), ranges(global = true))
        assertEquals(listOf(1000L, 20000L), ranges(show = true))
        // Text or an analysis of other audio never supplies ranges.
        assertNull(ranges(show = true, transcript = adTranscript.copy(revision = "new")))
        assertNull(ranges(show = true, transcript = adTranscript.copy(source = "online")))
        assertNull(ranges(show = true, transcript = adTranscript.copy(state = "partial")))
        assertNull(ranges(show = true, transcript = null))
    }

    @Test fun `an episode choice wins over the show and an outdated opt-in falls back to it`() {
        val current = adSelectionRevision(adAnalysis)
        assertNull(ranges(choice = EpisodeAdPreferenceEntity("e", current, false), show = true))
        assertNull(ranges(choice = EpisodeAdPreferenceEntity("e", "r:0", false), show = true))
        assertEquals(emptyList<Long>(), ranges(choice = EpisodeAdPreferenceEntity("e", current, true), show = true))
        assertNull(ranges(choice = EpisodeAdPreferenceEntity("e", "r:0", true), global = true))
        assertEquals(listOf(1000L, 20000L), ranges(choice = EpisodeAdPreferenceEntity("e", "r:0", true), show = true))
    }

    @Test fun `reviewed exclusions survive the show setting and the episode switch`() = fixture { db, _, _ ->
        db.library().putEpisode(EpisodeEntity("e", "p", "g", "Episode", "https://example.test/a", localFile = "/audio", mediaFingerprint = "f", durationMs = 60_000))
        db.library().putTranscript(adTranscript)
        db.library().putAnalysis(adAnalysis)
        val understanding = EpisodeUnderstanding(db, object : dev.distillpod.android.ai.AiGateway {
            override suspend fun complete(instructions: String, input: String, onDelta: (String) -> Unit) = error("Unexpected request")
        }, {}, {})
        suspend fun skipped() = ranges(db.library().analysis("e")!!, db.automation().ad("e"), show = true)
        understanding.approveAd("e", 0, false)
        assertEquals(listOf(20000L), skipped())
        setEpisodeAdSkipping(db, "e", false, showSkips = true)
        assertNull(skipped())
        // Turning the episode off and on again keeps what the show skipped and what the review excluded.
        setEpisodeAdSkipping(db, "e", true, showSkips = true)
        assertEquals(listOf(20000L), skipped())
        understanding.approveAd("e", 0, true)
        assertEquals(listOf(1000L, 20000L), skipped())
    }

    private suspend fun AppDatabase.stage(id: String) = automation().jobs().single { it.episodeId == id }.stage

    @Test fun `a blocked job does not stop later episodes while running work stays serialized`() = fixture { db, _, _ ->
        val file = java.io.File.createTempFile("episode", ".mp3")
        try {
            db.automation().putShow(ShowAutomationEntity("p", 0, true))
            // Android refused the background download start (#138); only the user can resume it.
            db.library().putEpisode(EpisodeEntity("a", "p", "a", "A", "https://example.test/a", downloadState = "paused", error = DOWNLOAD_BLOCKED_MESSAGE))
            // Transcribed, but its analysis was left without running work.
            db.library().putEpisode(EpisodeEntity("b", "p", "b", "B", "https://example.test/b", localFile = file.path, downloadState = "downloaded", mediaFingerprint = "f"))
            db.library().putTranscript(TranscriptEntity("b", "r", "f", "tiny", "en", state = "ready"))
            db.library().putAnalysis(AnalysisEntity("b", "r", state = "stale"))
            db.library().putEpisode(EpisodeEntity("c", "p", "c", "C", "https://example.test/c"))
            db.library().putEpisode(EpisodeEntity("d", "p", "d", "D", "https://example.test/d"))
            db.automation().insertJob(EpisodeAutomationEntity("a", "p"))
            db.automation().insertJob(EpisodeAutomationEntity("b", "p", "analyzing"))
            db.automation().insertJob(EpisodeAutomationEntity("c", "p"))
            db.automation().insertJob(EpisodeAutomationEntity("d", "p"))
            val downloads = mutableListOf<String>()
            val processor = AutomationProcessor(db, { true }, { id ->
                downloads += id
                db.library().putEpisode(db.library().episode(id)!!.copy(downloadState = "queued"))
            }, { error("Unexpected transcript") }, { error("Unexpected analysis") })
            processor.advance()
            assertEquals(listOf("c"), downloads)
            assertEquals("blocked", db.stage("a"))
            assertEquals("blocked", db.stage("b"))
            assertEquals("downloading", db.stage("c"))
            // D waits for C's active download; blocked jobs do not count as pending work.
            assertEquals("queued", db.stage("d"))
            processor.advance()
            assertEquals(listOf("c"), downloads)
        } finally { file.delete() }
    }

    @Test fun `clearing a blocker resumes the job`() = fixture { db, _, _ ->
        val file = java.io.File.createTempFile("episode", ".mp3")
        try {
            db.automation().putShow(ShowAutomationEntity("p", 0, true))
            val a = EpisodeEntity("a", "p", "a", "A", "https://example.test/a", downloadState = "paused", error = DOWNLOAD_BLOCKED_MESSAGE, mediaFingerprint = "f")
            db.library().putEpisode(a)
            db.library().putEpisode(EpisodeEntity("b", "p", "b", "B", "https://example.test/b"))
            db.automation().insertJob(EpisodeAutomationEntity("a", "p"))
            db.automation().insertJob(EpisodeAutomationEntity("b", "p"))
            val actions = mutableListOf<String>()
            val processor = AutomationProcessor(db, { true }, { id ->
                actions += "download:$id"
                db.library().putEpisode(db.library().episode(id)!!.copy(downloadState = "queued"))
            }, { id ->
                actions += "transcribe:$id"
                db.library().putTranscript(TranscriptEntity(id, "r", "f", "tiny", "en", state = "waiting_model"))
            }, { error("Unexpected analysis") })
            processor.advance()
            assertEquals(listOf("download:b"), actions)
            assertEquals("blocked", db.stage("a"))
            // Resume in the app re-queues A's request itself.
            db.library().putEpisode(a.copy(downloadState = "queued", error = null))
            processor.advance()
            assertEquals("downloading", db.stage("a"))
            assertEquals(listOf("download:b"), actions)
            db.library().putEpisode(a.copy(localFile = file.path, downloadState = "downloaded", error = null))
            processor.advance()
            assertEquals(listOf("download:b", "transcribe:a"), actions)
            // Without a model the transcript waits; later jobs are not held behind it.
            assertEquals("blocked", db.stage("a"))
            db.library().putTranscript(db.library().transcript("a")!!.copy(state = "queued"))
            processor.advance()
            assertEquals("transcribing", db.stage("a"))
            assertEquals(listOf("download:b", "transcribe:a"), actions)
        } finally { file.delete() }
    }

}
