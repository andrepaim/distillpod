package dev.distillpod.android
import org.json.JSONObject
import org.json.JSONArray

class ResponseStream(private val web: Boolean = false) {
    private val items = sortedMapOf<Int, JSONObject>()
    private val annotations = mutableMapOf<Pair<Int, Int>, MutableMap<Int, JSONObject>>()
    private val text = StringBuilder()
    private var completed: JSONObject? = null
    private var failed = false
    fun accept(data: String, onDelta: (String) -> Unit = {}) {
        check(!failed) { "Response failed" }
        val event = JSONObject(data)
        when(event.optString("type")) {
            "response.output_text.delta" -> {
                check(completed == null)
                val delta = event.getString("delta")
                text.append(delta)
                require(text.length <= 128000) { "Response exceeds the supported size" }
                onDelta(delta)
            }
            "response.output_item.done" -> if (web) {
                require(items.size < 128)
                items[event.getInt("output_index")] = event.getJSONObject("item")
            }
            "response.output_text.annotation.added" -> if (web) {
                val key = event.getInt("output_index") to event.getInt("content_index")
                require(annotations.size < 128)
                val part = annotations.getOrPut(key) { sortedMapOf() }
                require(part.size < 64)
                part[event.getInt("annotation_index")] = event.getJSONObject("annotation")
            }
            "response.completed" -> {
                check(event.getJSONObject("response").getString("status") == "completed")
                completed = event.getJSONObject("response")
            }
            "response.failed", "response.incomplete", "error" -> {
                failed = true
                val code = event.optJSONObject("response")?.optJSONObject("error")?.optString("code")
                    ?: event.optJSONObject("error")?.optString("code") ?: event.optString("code")
                if (code in listOf("subscription_sharing_usage_limit_exceeded", "subscription_sharing_usage_unavailable", "insufficient_quota")) throw QuotaExceeded()
                if (code == "rate_limit_exceeded") throw AiRateLimited()
                error("Response did not complete")
            }
        }
    }
    fun result(): String { check(completed != null && !failed) { "Response stream interrupted" }; return text.toString() }
    internal fun webAnswer(): WebAnswer {
        check(!failed)
        // Subscription streams can omit output or annotations in the final event.
        val output = checkNotNull(completed).optJSONArray("output")
        val fromItems = output == null || output.length() == 0
        val result = if (fromItems) JSONArray(items.values.toList()) else checkNotNull(output)
        for (i in 0 until result.length()) {
            val content = result.getJSONObject(i).optJSONArray("content") ?: continue
            val index = if (fromItems) items.keys.elementAt(i) else i
            for (j in 0 until content.length()) {
                val streamed = annotations[index to j] ?: continue
                val part = content.getJSONObject(j)
                if ((part.optJSONArray("annotations")?.length() ?: 0) < streamed.size)
                    part.put("annotations", JSONArray(streamed.values.toList()))
            }
        }
        return parseWebAnswer(result)
    }
}
