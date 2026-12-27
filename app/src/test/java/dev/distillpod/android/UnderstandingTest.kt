package dev.distillpod.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.distillpod.android.ai.*
import dev.distillpod.android.data.*
import kotlinx.coroutines.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnderstandingTest {
    private fun database() = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
    private suspend fun seed(db: AppDatabase, long: Boolean = false) {
        val dao = db.library()
        dao.putPodcast(PodcastEntity("p", "https://example.test/feed", "Show"))
        dao.putEpisode(EpisodeEntity("e", "p", "guid", "Episode", "https://example.test/audio", durationMs = 80000, mediaFingerprint = "fingerprint"))
        dao.putTranscript(TranscriptEntity("e", "r", "fingerprint", "tiny", "en", state = "ready", durationMs = 80000, processedMs = 80000))
        dao.putCoverage(CoverageEntity("e", "r", 0, 80000))
        dao.putSegments((0 until if (long) 8 else 1).map { SegmentEntity("e", "r", it * 10000L, (it + 1) * 10000L,
            "Consistent practice builds useful skills." + if (long) " Supporting detail.".repeat(400) else "") })
    }
    @Test fun `long analysis reuses completed parts after quota and normalizes approved ranges`() = runBlocking {
        val db = database()
        try {
            seed(db, true); var calls = 0
            val ai = object : AiGateway {
                override suspend fun complete(instructions: String, input: String, onDelta: (String) -> Unit): AiText {
                    calls++
                    if (calls == 2) throw QuotaExceeded()
                    if (instructions.startsWith("Combine")) return AiText("""{"summary":"Practice improves skills over time."}""", "fixture")
                    val segments = JSONArray(input); val first = segments.getJSONObject(0)
                    return AiText(JSONObject().put("summary", "Practice improves skills over time.")
                        .put("chapters", JSONArray().put(JSONObject().put("startMs", first.getLong("startMs")).put("title", "Practice")))
                        .put("ads", JSONArray().put(JSONObject().put("startMs", first.getLong("startMs")).put("endMs", first.getLong("endMs")).put("reason", "Fixture promotion"))).toString(), "fixture")
                }
            }
            val repo = EpisodeUnderstanding(db, ai, {}, {})
            repo.analyze("e"); repo.runAnalysis("e")
            assertEquals("waiting_quota", db.library().analysis("e")!!.state)
            assertEquals(1, db.library().analysisParts("e", "r").size)
            repo.analyze("e"); repo.runAnalysis("e")
            val row = db.library().analysis("e")!!
            assertEquals(row.error, "succeeded", row.state)
            val parts = transcriptParts(db.library().segments("e", "r")).size
            assertEquals(parts + 2, calls)
            assertEquals(parts, row.completedParts)
            val ads = JSONArray(row.adsJson)
            assertTrue(ads.length() > 0); assertFalse(ads.getJSONObject(0).getBoolean("approved"))
            assertFalse(ads.getJSONObject(0).getBoolean("reviewed"))
            repo.approveAd("e", 0, true)
            assertTrue(JSONArray(db.library().analysis("e")!!.adsJson).getJSONObject(0).getBoolean("approved"))
        } finally { db.close() }
    }
    @Test fun `invalid timestamps are rejected instead of becoming seek targets`() {
        val segments = listOf(SegmentEntity("e", "r", 1000, 10000, "Source"))
        assertThrows(IllegalArgumentException::class.java) { validatedAnalysis("""{"summary":"Source summary.","chapters":[{"startMs":1234,"title":"Invented"}],"ads":[]}""", segments) }
        assertThrows(IllegalArgumentException::class.java) { validatedAnalysis("""{"summary":"Source summary.","chapters":[],"ads":[{"startMs":1000,"endMs":5000,"reason":"Not a source boundary"}]}""", segments) }
    }
    @Test fun `chat validates sources and retry reuses one durable question`() = runBlocking {
        val db = database()
        try {
            seed(db); var calls = 0
            val ai = object : AiGateway { override suspend fun complete(instructions: String, input: String, onDelta: (String) -> Unit): AiText {
                calls++; onDelta("""{"answer":"Practice builds skills""")
                return AiText(if (calls == 1) """{"answer":"Practice builds useful skills.","supported":true,"sources":[999999]}""" else """{"answer":"Practice builds useful skills.","supported":true,"sources":[0]}""", "fixture")
            } }
            val repo = EpisodeUnderstanding(db, ai, {}, {})
            val id = repo.ask("e", "How does practice help?")
            assertEquals(id, repo.ask("e", "How does practice help?"))
            repo.runReply(id)
            assertEquals("failed", db.library().message(id)!!.state)
            assertTrue(db.library().message(id)!!.text.startsWith("Practice"))
            repo.retryReply(id); repo.runReply(id)
            assertEquals("succeeded", db.library().message(id)!!.state)
            assertEquals("[0]", db.library().message(id)!!.sourcesJson)
            assertEquals(1, db.library().messages().count { it.role == "user" })
            assertEquals(2, calls)
        } finally { db.close() }
    }
    @Test fun `fact check sends only the lookup to web search and keeps both kinds of evidence`() = runBlocking {
        val db = database()
        try {
            seed(db)
            MockWebServer().use { server ->
                val token = """{"access_token":"test","refresh_token":"refresh","client_id":"client","subject":"account","expires_at":9999999999999}"""
                val auth = AuthSession({ token }, { error("Unexpected credential write") }, server.url("/auth/"))
                val gateway = ChatGptGateway(auth, { "fixture" }, SubscriptionProvider(server.url("/v1/")))
                server.enqueue(MockResponse().setBody("""{"models":[{"slug":"fixture","visibility":"list"}]}"""))
                val reply = """{"answer":"Practice helps.","supported":true,"sources":[0],"webQuery":"Does practice improve skills?"}"""
                val delta = JSONObject().put("type", "response.output_text.delta").put("delta", reply)
                server.enqueue(MockResponse().setBody("data: $delta\n\ndata: " + """{"type":"response.completed","response":{"status":"completed"}}""" + "\n\n"))
                val web = """{"type":"response.completed","response":{"status":"completed","output":[
                    {"type":"web_search_call","status":"completed"},
                    {"type":"message","role":"assistant","status":"completed","content":[{"type":"output_text",
                    "text":"Studies agree. [1]","annotations":[{"type":"url_citation","url":"https://study.test/report","start_index":15,"end_index":18}]}]}]}}"""
                server.enqueue(MockResponse().setBody("data: " + JSONObject(web) + "\n\n"))
                val repo = EpisodeUnderstanding(db, gateway, {}, {})
                val id = repo.ask("e", "Fact check the claim for my private project")
                repo.runReply(id)
                val row = db.library().message(id)!!
                assertEquals(row.error, "succeeded", row.state)
                assertEquals(3, server.requestCount)
                server.takeRequest()
                assertFalse(JSONObject(server.takeRequest().body.readUtf8()).has("tools"))
                val search = JSONObject(server.takeRequest().body.readUtf8())
                assertEquals("web_search", search.getJSONArray("tools").getJSONObject(0).getString("type"))
                assertFalse(search.getBoolean("store"))
                assertEquals("Does practice improve skills?", search.getJSONArray("input").getJSONObject(0).getString("content"))
                assertTrue(row.text.contains("Practice helps."))
                assertTrue(row.text.contains("From the web"))
                assertTrue(row.text.contains("Studies agree."))
                assertEquals(0L, JSONArray(row.sourcesJson).getLong(0))
                val restored = database()
                try {
                    val backup = LibraryBackup(restored)
                    backup.merge(backup.preview(LibraryBackup(db).export().inputStream()))
                    val copy = restored.library().message(id)!!
                    val webAnswer = WebAnswer.read(copy.text, JSONArray(copy.sourcesJson).getJSONObject(1))
                    assertEquals("https://study.test/report", webAnswer.links.single().url)
                } finally { restored.close() }
            }
        } finally { db.close() }
    }
    @Test fun `search denial preserves the episode and retry can return web evidence without timestamps`() = runBlocking {
        val db = database()
        try {
            seed(db)
            var first = true
            val ai = object : AiGateway {
                override suspend fun complete(instructions: String, input: String, onDelta: (String) -> Unit) =
                    AiText(if (first) """{"answer":"Practice helps.","supported":true,"sources":[0],"webQuery":"Evidence?"}"""
                        else """{"answer":"No specific evidence here.","supported":false,"sources":[],"webQuery":"Evidence?"}""", "fixture")
                override suspend fun searchWeb(query: String): WebAnswer {
                    if (first) throw AccountEntitlementDenied()
                    return WebAnswer("Study [study.test]", listOf(WebLink(6, "https://study.test/a")))
                }
            }
            val repo = EpisodeUnderstanding(db, ai, {}, {})
            val id = repo.ask("e", "Is there outside evidence?")
            repo.runReply(id)
            val partial = db.library().message(id)!!
            assertEquals("failed", partial.state)
            assertTrue(partial.error!!.contains("Web search unavailable"))
            assertEquals("Practice helps.", partial.text)
            assertEquals("[0]", partial.sourcesJson)
            first = false
            repo.retryReply(id)
            repo.runReply(id)
            val row = db.library().message(id)!!
            assertEquals("succeeded", row.state)
            assertTrue(row.text.startsWith("The selected transcript excerpts do not support"))
            assertEquals(1, JSONArray(row.sourcesJson).length())
            assertTrue(row.text.contains("Study [study.test]"))
        } finally { db.close() }
    }

    @Test fun `late error from a cancelled attempt cannot replace a successful retry`() = runBlocking {
        val db = database()
        try {
            seed(db)
            val started = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); var calls = 0
            val ai = object : AiGateway { override suspend fun complete(instructions: String, input: String, onDelta: (String) -> Unit): AiText {
                if (++calls == 1) { started.complete(Unit); release.await(); throw java.io.IOException("Old transport failure") }
                return AiText("""{"answer":"Practice builds useful skills.","supported":true,"sources":[0]}""", "fixture")
            } }
            val repo = EpisodeUnderstanding(db, ai, {}, {})
            val id = repo.ask("e", "How does practice help?")
            val old = launch { repo.runReply(id) }
            started.await()
            db.library().putMessage(db.library().message(id)!!.copy(state = "failed"))
            repo.retryReply(id); repo.runReply(id)
            release.complete(Unit); old.join()
            assertEquals("succeeded", db.library().message(id)!!.state)
        } finally { db.close() }
    }
    @Test fun `partial JSON decoding handles escaped text without publishing source metadata`() {
        assertEquals("Hello\nworld \"yes\"", streamedAnswer("""{"answer":"Hello\nworld \"yes\""""))
        assertEquals("Hello", streamedAnswer("""{"answer":"Hello\u00"""))
        assertEquals("", streamedAnswer("""{"sources":[0]}"""))
    }
    @Test fun `unsupported answer stays visibly qualified and offers no misleading source links`() = runBlocking {
        val db = database()
        try {
            seed(db)
            val ai = object : AiGateway { override suspend fun complete(instructions: String, input: String, onDelta: (String) -> Unit) =
                AiText("""{"answer":"That information is unavailable here.","supported":false,"sources":[]}""", "fixture") }
            val repo = EpisodeUnderstanding(db, ai, {}, {})
            val id = repo.ask("e", "What did the speaker eat for breakfast?")
            repo.runReply(id)
            val row = db.library().message(id)!!
            assertEquals("succeeded", row.state)
            assertTrue(row.text.startsWith("The selected transcript excerpts do not support"))
            assertEquals("[]", row.sourcesJson)
        } finally { db.close() }
    }
    @Test fun `pausing after the work finished leaves the completed result intact`() = runBlocking {
        val db = database()
        try {
            seed(db); val dao = db.library()
            val ai = object : AiGateway { override suspend fun complete(instructions: String, input: String, onDelta: (String) -> Unit): AiText = error("No request expected") }
            val understanding = EpisodeUnderstanding(db, ai, {}, {})
            val explanations = MomentExplanation(db, ai) {}
            dao.putDistillation(DistillationEntity("m", "e", 0, 10000, excerpt = "Consistent practice builds useful skills.", state = "ready"))
            val analysis = AnalysisEntity("e", "r", state = "succeeded", summary = "Practice improves skills.", completedParts = 1, totalParts = 1)
            val reply = MessageEntity("reply", "e", "assistant", "Practice builds useful skills.", state = "succeeded", revision = "r")
            val explanation = ResearchEntity("x", "m", state = "succeeded", report = "Practice compounds over time.")
            dao.putAnalysis(analysis); dao.putMessage(reply); dao.putResearch(explanation)
            understanding.pauseAnalysis("e"); understanding.pauseReply("reply"); explanations.pause("x")
            assertEquals(analysis, dao.analysis("e"))
            assertEquals(reply, dao.message("reply"))
            assertEquals(explanation, dao.research("x"))
            for (state in listOf("queued", "running")) {
                dao.putAnalysis(analysis.copy(state = state, summary = "")); dao.putMessage(reply.copy(state = state, text = "Practice")); dao.putResearch(explanation.copy(state = state, report = ""))
                understanding.pauseAnalysis("e"); understanding.pauseReply("reply"); explanations.pause("x")
                assertEquals("failed" to "Analysis paused. Completed parts are saved.", dao.analysis("e")!!.let { it.state to it.error })
                assertEquals("failed" to "This reply is incomplete. Retry when ready.", dao.message("reply")!!.let { it.state to it.error })
                assertEquals("Practice", dao.message("reply")!!.text)
                assertEquals("failed" to "Explanation paused. Your source is saved.", dao.research("x")!!.let { it.state to it.error })
            }
            for (state in listOf("waiting_quota", "waiting_auth")) {
                val waiting = analysis.copy(state = state, error = "Waiting"); dao.putAnalysis(waiting)
                understanding.pauseAnalysis("e")
                assertEquals(waiting, dao.analysis("e"))
            }
        } finally { db.close() }
    }
}
