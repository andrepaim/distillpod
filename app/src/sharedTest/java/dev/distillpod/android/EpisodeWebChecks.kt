package dev.distillpod.android

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import dev.distillpod.android.data.MessageEntity
import dev.distillpod.android.features.EpisodeReply
import dev.distillpod.android.ui.theme.DistillTheme
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

abstract class EpisodeWebChecks {
    @get:Rule val compose = createQueuedAndroidComposeRule<ComponentActivity>()
    private val url = "https://study.test/path?q=one&lang=en"
    private val episode = "Practice helps."
    private val web = WebAnswer("Studies agree. [study.test]", listOf(WebLink(15, url)))
    private val row = MessageEntity("a", "e", "assistant", episode + WebAnswer.SEPARATOR + web.text,
        sourcesJson = JSONArray().put(5000).put(web.metadata(episode.length)).toString())

    @Test fun timestampsPlayAndInlineCitationsOpenOriginalAddress() {
        var played: Long? = null
        var opened: String? = null
        compose.setContent { DistillTheme { Column { EpisodeReply(row, true, { played = it }, { opened = it }) } } }
        compose.onNodeWithText("From the episode").assertIsDisplayed()
        compose.onNodeWithText(episode).assertIsDisplayed()
        compose.onNodeWithText("Source ·", substring = true).performClick()
        assertEquals(5000L, played)
        compose.onNodeWithText("From the web").assertIsDisplayed()
        val online = compose.onNodeWithText(web.text)
        val layouts = mutableListOf<TextLayoutResult>()
        online.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val box = layouts.single().getBoundingBox(web.text.indexOf("study"))
        online.performTouchInput { click(box.center) }
        compose.waitForIdle()
        assertEquals(url, opened)
    }

    @Test fun olderTranscriptDisablesOnlySeeking() {
        compose.setContent { DistillTheme { Column { EpisodeReply(row, false, {}, {}) } } }
        compose.onNodeWithText("Source ·", substring = true).assertDoesNotExist()
        val text = compose.onNodeWithText(web.text).fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals(url, (text.getLinkAnnotations(0, text.length).single().item as LinkAnnotation.Url).url)
    }

    @Test fun unsafeRestoreDisablesOnlyWebLink() {
        val bad = row.copy(sourcesJson = row.sourcesJson.replace("https:", "javascript:"))
        compose.setContent { DistillTheme { Column { EpisodeReply(bad, true, {}, {}) } } }
        compose.onNodeWithText("Source ·", substring = true).assertIsDisplayed()
        val text = compose.onNodeWithText("Studies", substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertTrue(text.getLinkAnnotations(0, text.length).isEmpty())
    }

    @Test fun rejectsMissingSearchOrCitationsUnsafeUrlsAndBadRanges() {
        val result = """[{"type":"web_search_call","status":"completed"},{"type":"message","role":"assistant",
            "content":[{"type":"output_text","text":"🧪 Evidence. [1]","annotations":[
            {"type":"url_citation","url":"$url","start_index":12,"end_index":15}]}]}]"""
        assertEquals("🧪 Evidence. [study.test]", parseWebAnswer(JSONArray(result)).text)
        for (invalid in listOf(result.replace("completed", "failed"), result.replace("url_citation", "other"),
            result.replace(url, "file:///etc/foo"), result.replace(url, "https://fake@study.test"),
            result.replace(":15", ":8000"), result.replace(":12", ":-1"))) {
            assertTrue(runCatching { parseWebAnswer(JSONArray(invalid)) }.isFailure)
        }
    }
}
