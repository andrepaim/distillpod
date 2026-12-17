package dev.distillpod.android
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ResponseStreamTest {
    @Test fun `requires completed event and concatenates deltas`() {
        val parser = ResponseStream()
        parser.accept("""{"type":"response.output_text.delta","delta":"hello"}""")
        parser.accept("""{"type":"response.output_text.delta","delta":" world"}""")
        assertThrows(IllegalStateException::class.java) { parser.result() }
        parser.accept("""{"type":"response.completed","response":{"status":"completed"}}""")
        assertEquals("hello world", parser.result())
    }
    @Test fun `failed response never returns partial output`() {
        val parser = ResponseStream()
        parser.accept("""{"type":"response.output_text.delta","delta":"partial"}""")
        assertThrows(IllegalStateException::class.java) { parser.accept("""{"type":"response.failed"}""") }
        assertThrows(IllegalStateException::class.java) { parser.result() }
    }
    @Test fun `structured allowance failures remain quota errors after streaming starts`() {
        listOf("subscription_sharing_usage_limit_exceeded", "subscription_sharing_usage_unavailable").forEach { code ->
            val parser = ResponseStream()
            parser.accept("""{"type":"response.output_text.delta","delta":"partial"}""")
            assertThrows(QuotaExceeded::class.java) { parser.accept("""{"type":"response.failed","response":{"error":{"code":"$code"}}}""") }
            assertThrows(IllegalStateException::class.java) { parser.result() }
        }
    }
    @Test fun `web citations can arrive separately from output and completion`() {
        val stream = ResponseStream(web = true)
        stream.accept("""{"type":"response.output_item.done","output_index":0,"item":{"type":"web_search_call","status":"completed"}}""")
        stream.accept("""{"type":"response.output_text.annotation.added","output_index":1,"content_index":0,"annotation_index":0,
            "annotation":{"type":"url_citation","start_index":7,"end_index":10,"url":"https://study.test/a"}}""")
        stream.accept("""{"type":"response.output_item.done","output_index":1,"item":{"type":"message","role":"assistant",
            "content":[{"type":"output_text","text":"Facts. [1]","annotations":[]}]}}""")
        assertThrows(IllegalStateException::class.java) { stream.webAnswer() }
        stream.accept("""{"type":"response.completed","response":{"status":"completed","output":[]}}""")
        assertEquals("Facts. [study.test]", stream.webAnswer().text)
    }

    @Test fun `markdown requires corroboration by a completed search action`() {
        fun answer(consulted: String): WebAnswer {
            val stream = ResponseStream(web = true)
            stream.accept("""{"type":"response.completed","response":{"status":"completed","output":[
                {"type":"web_search_call","status":"completed","action":{"sources":[{"url":"$consulted"}]}},
                {"type":"message","role":"assistant","content":[{"type":"output_text","annotations":[],
                    "text":"See [report](https://study.test/a)."}]}]}}""")
            return stream.webAnswer()
        }
        assertEquals("See [study.test].", answer("https://study.test/a").text)
        assertThrows(IllegalArgumentException::class.java) { answer("https://study.test/b") }
    }

    @Test fun `two citations on the same sentence retain the claim and both links`() {
        val stream = ResponseStream(web = true)
        stream.accept("""{"type":"response.completed","response":{"status":"completed","output":[
            {"type":"web_search_call","status":"completed"},
            {"type":"message","role":"assistant","content":[{"type":"output_text","text":"Claim one. More details.",
                "annotations":[{"type":"url_citation","start_index":0,"end_index":10,"url":"https://one.test/a"},
                    {"type":"url_citation","start_index":0,"end_index":10,"url":"https://two.test/b"}]}]}]}}""")
        assertEquals("Claim one. [one.test] [two.test] More details.", stream.webAnswer().text)
    }
}
