package dev.distillpod.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.distillpod.android.data.*
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xml.sax.SAXException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** #146: a failed refresh records why, so the affected show can explain the problem. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedRefreshErrorTest {
    @Test fun `reasons distinguish connection, server status and unreadable feeds`() {
        val offline = "Couldn't reach the feed. Check your connection and try again."
        assertEquals(offline, feedRefreshError(UnknownHostException("feeds.example.test")))
        assertEquals(offline, feedRefreshError(ConnectException("refused")))
        assertEquals(offline, feedRefreshError(SocketTimeoutException("timeout")))
        assertEquals("The feed address no longer works (HTTP 404).", feedRefreshError(FeedHttpException(404)))
        assertEquals("The feed address no longer works (HTTP 410).", feedRefreshError(FeedHttpException(410)))
        assertEquals("The feed refused access (HTTP 403).", feedRefreshError(FeedHttpException(403)))
        assertEquals("The feed server had a problem (HTTP 503). Try again later.", feedRefreshError(FeedHttpException(503)))
        assertEquals("The feed server answered HTTP 429.", feedRefreshError(FeedHttpException(429)))
        assertEquals("The feed couldn't be read. It may not be a valid podcast feed.", feedRefreshError(SAXException("bad xml")))
        // Raw exception text can contain URLs or provider details, so unknown failures stay generic.
        assertEquals("The feed couldn't be refreshed.", feedRefreshError(IllegalStateException("https://private.example.test/token")))
        // The generic text stored by earlier versions repeats the notice's own reassurance.
        assertEquals("The feed couldn't be refreshed.", feedErrorText("Refresh failed. Saved episodes are still available."))
        assertEquals("The feed refused access (HTTP 403).", feedErrorText("The feed refused access (HTTP 403)."))
    }

    @Test fun `a temporary publisher failure recovers silently within one refresh`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            MockWebServer().use { server ->
                db.library().putPodcast(PodcastEntity("p", server.url("/rss").toString(), "Show"))
                server.enqueue(MockResponse().setResponseCode(503))
                server.enqueue(MockResponse().setResponseCode(304))
                PodcastRepository(db, OkHttpClient()).refreshAll()
                assertEquals(2, server.requestCount)
                assertNull(db.library().podcast("p")!!.error)
            }
        } finally { db.close() }
    }

    @Test fun `offline manual refresh defers the selected scope and keeps stored shows intact`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            val show = PodcastEntity("p", "https://example.test/rss", "Show", refreshedAt = 123)
            db.library().putPodcast(show)
            val queued = mutableListOf<String>()
            val http = OkHttpClient.Builder().addInterceptor { throw AssertionError("unexpected offline fetch") }.build()
            val repo = PodcastRepository(db, http, onFeedNeeded = { queued += it }, online = { false })
            assertEquals("You're offline. We'll refresh when you're back online.", repo.manualRefresh(null))
            assertEquals("You're offline. We'll refresh when you're back online.", repo.manualRefresh("p"))
            assertEquals(listOf("", "p"), queued)
            assertEquals(show, db.library().podcast("p"))
        } finally { db.close() }
    }

    @Test fun `an unreachable publisher on a connected phone still gets a show-specific error`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            db.library().putPodcast(PodcastEntity("p", "https://example.test/feed", "Show"))
            var requests = 0
            val http = OkHttpClient.Builder().addInterceptor { requests++; throw ConnectException() }.build()
            val repo = PodcastRepository(db, http, online = { true })
            val message = repo.manualRefresh("p")
            assertEquals(3, requests)
            assertEquals("Couldn't reach the feed. Check your connection and try again.", message)
            assertEquals(message, db.library().podcast("p")!!.error)
        } finally { db.close() }
    }

    @Test fun `losing the connection midway stops the batch without recording publisher errors`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            for (id in listOf("a", "b")) db.library().putPodcast(PodcastEntity(id, "https://example.test/$id", id))
            var connected = true
            val queued = mutableListOf<String>()
            var requests = 0
            val http = OkHttpClient.Builder().addInterceptor {
                requests++
                connected = false
                throw UnknownHostException()
            }.build()
            val repo = PodcastRepository(db, http, onFeedNeeded = { queued += it }, online = { connected })
            assertTrue(repo.manualRefresh(null).contains("offline"))
            assertEquals(1, requests)
            assertEquals(listOf(""), queued)
            assertTrue(db.library().podcasts().all { it.error == null })
        } finally { db.close() }
    }

    @Test fun `manual results distinguish partial and total failure and respect publisher retry limits`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            MockWebServer().use { server ->
                for (id in listOf("a", "b")) db.library().putPodcast(PodcastEntity(id, server.url("/$id").toString(), id))
                val repo = PodcastRepository(db, OkHttpClient())
                server.enqueue(MockResponse().setResponseCode(503).addHeader("Retry-After", "300"))
                server.enqueue(MockResponse().setResponseCode(304))
                assertEquals("Some shows couldn't refresh.", repo.manualRefresh(null))
                repeat(2) { server.enqueue(MockResponse().setResponseCode(404)) }
                assertEquals("Couldn't refresh your shows.", repo.manualRefresh(null))
                assertEquals(4, server.requestCount)
                server.enqueue(MockResponse().setResponseCode(304))
                assertEquals("Feed refresh finished", repo.manualRefresh("a"))
                assertNull(db.library().podcast("a")!!.error)
            }
        } finally { db.close() }
    }

    @Test fun `refresh stores the reason and a later success clears it`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            MockWebServer().use { server ->
                db.library().putPodcast(PodcastEntity("p", server.url("/rss").toString(), "Show"))
                val repo = PodcastRepository(db, OkHttpClient())
                server.enqueue(MockResponse().setResponseCode(404))
                assertTrue(runCatching { repo.refresh("p") }.isFailure)
                assertEquals("The feed address no longer works (HTTP 404).", db.library().podcast("p")!!.error)
                server.enqueue(MockResponse().setBody("""<rss version="2.0"><channel><title>Show</title><item><guid>a</guid><title>A</title>
                    <enclosure url="https://example.test/a.mp3" type="audio/mpeg" length="1"/></item></channel></rss>"""))
                repo.refresh("p")
                assertNull(db.library().podcast("p")!!.error)
            }
        } finally { db.close() }
    }
}
