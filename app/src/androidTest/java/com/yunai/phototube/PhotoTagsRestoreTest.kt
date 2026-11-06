package com.yunai.phototube

import androidx.compose.ui.test.*
import okhttp3.mockwebserver.*
import org.json.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class PhotoTagsRestoreTest : RemoteAppTest() {
    private val removed = AtomicBoolean(false)
    private val failDetail = AtomicBoolean(false)
    private val mutations = AtomicInteger()
    override fun readFixture(request: RecordedRequest): MockResponse? {
        if(request.requestUrl!!.encodedPath=="/api/v1/tags") return MockResponse().setHeader("Content-Type","application/json")
            .setBody("""{"items":[{"id":7,"name":"风景","assetCount":1},{"id":8,"name":"旅行","assetCount":0}],"nextCursor":null}""")
        if (request.requestUrl!!.encodedPath != "/api/v1/assets/restore-0") return null
        if (failDetail.get()) return MockResponse().setResponseCode(503).setHeader("Content-Type", "application/json")
            .setBody("""{"code":"UNAVAILABLE","message":"标签详情暂不可用"}""")
        val body = JSONObject().put("id", "restore-0").put("kind", "PHOTO").put("state", "BROWSABLE")
            .put("fileName", fileName(0)).put("favorite", false).put("takenAt", "2026-09-01T00:00:00Z")
            .put("contentHash", "a".repeat(64)).put("width", 48).put("height", 32)
            .put("tags", if (removed.get()) JSONArray() else JSONArray().put(
                JSONObject().put("id", 7).put("name", "风景").put("source", "RULE")))
        return MockResponse().setHeader("Content-Type", "application/json").setBody(body.toString())
    }
    override fun mutationFixture(request: RecordedRequest): MockResponse {
        mutations.incrementAndGet()
        if (request.method != "DELETE" || request.requestUrl!!.encodedPath != "/api/v1/assets/restore-0/tags/7") {
            return MockResponse().setResponseCode(405)
        }
        removed.set(true); failDetail.set(true)
        return MockResponse().setResponseCode(204)
    }
    private fun openTags() {
        rule.onNodeWithTag("asset-restore-0").performClick(); waitTag("media-viewer")
        rule.onNodeWithContentDescription("照片与视频信息").performClick()
        rule.waitUntil(10000) { rule.onAllNodesWithText("编辑标签").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("编辑标签").performClick()
        waitTag("remove-photo-tag-7")
    }
    @Test fun tagPickerRestoresAndCancellingDoesNotAttachTag() {
        openTags()
        waitTag("pick-tag-8")
        rule.activityRule.scenario.recreate()
        waitTag("pick-tag-8")
        rule.onNodeWithContentDescription("返回照片信息").performClick()
        rule.waitUntil(10000) {rule.onAllNodesWithTag("pick-tag-8").fetchSemanticsNodes().isEmpty()}
        rule.onNodeWithText("编辑标签").assertExists()
        assertEquals(0, mutations.get())
    }
    @Test fun committedRemovalWithFailedRefreshStaysReadOnlyUntilReload() {
        openTags()
        rule.onNodeWithTag("remove-photo-tag-7").performClick()
        rule.waitUntil(10000) { rule.onAllNodesWithText("重新读取标签").fetchSemanticsNodes().isNotEmpty() }
        rule.activityRule.scenario.recreate()
        rule.onNodeWithTag("photo-tags-panel").assertExists()
        rule.onNodeWithText("操作已保存，标签读取失败，请重新读取。").assertExists()
        rule.onNodeWithText("重新读取标签").assertExists()
        rule.onNodeWithTag("remove-photo-tag-7").assertIsNotEnabled()
        rule.onNodeWithTag("detail-tag-search").assertIsNotEnabled()
        assertEquals(1, mutations.get())
        failDetail.set(false)
        rule.onNodeWithText("重新读取标签").performClick()
        rule.waitUntil(10000) { rule.onAllNodesWithTag("remove-photo-tag-7").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("detail-tag-search").assertIsEnabled()
        assertEquals("Reloading must not repeat the deletion", 1, mutations.get())
    }
}
