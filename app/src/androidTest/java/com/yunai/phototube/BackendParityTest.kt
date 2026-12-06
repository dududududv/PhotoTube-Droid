package com.yunai.phototube

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.remote.*
import com.yunai.phototube.ui.media.*
import com.yunai.phototube.ui.theme.PhotoTubeTheme
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.mockwebserver.*
import okhttp3.tls.*
import org.json.*
import org.junit.*
import org.junit.Assert.*
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/** Entirely synthetic IPv4 loopback transport. No saved session or local dev service is used. */
class BackendParityTest {
    @get:Rule val rule=createComposeRule()
    private lateinit var host:MockWebServer
    private lateinit var server:PhotoTubeServer
    private val requests=CopyOnWriteArrayList<RecordedRequest>()
    private val date="2026-11-01T00:00:00Z"
    private fun json(value:Any)=MockResponse().setHeader("Content-Type","application/json").setBody(value.toString())
    private fun fail(code:String,status:Int=409)=json(JSONObject().put("code",code).put("message",code)).setResponseCode(status)
    private fun person(id:String,name:String=id)=JSONObject().put("id",id).put("name",name).put("identities",JSONArray()).put("photoCount",2).put("videoCount",1).put("assetCount",3).put("cover",JSONObject.NULL).put("coverAssetId",JSONObject.NULL).put("createdAt",date).put("updatedAt",date)
    private fun album()=RemoteAlbum("album","测试相册","PATH_SYNC","TAKEN_AT_DESC",3,null,.5f,.5f,JSONObject())
    private fun config(version:Long=1,pattern:String="(?P<name>.+)\\.jpg")=JSONObject().put("version",version).put("pattern",pattern).put("nameGroup","name").put("identityGroup","").put("provider","FILENAME")
    private fun run(state:String="SUCCEEDED")=JSONObject().put("id","run").put("jobId","job").put("albumId","album").put("albumName","测试相册")
        .put("mode","INCREMENTAL").put("state",state).put("configVersion",1).put("totalAssets",3).put("processedAssets",3).put("matchedAssets",2).put("skippedAssets",1).put("failedAssets",0).put("createdAt",date).put("finishedAt",date).put("error",JSONObject.NULL)
    private fun feed(page:Int=1,snapshot:String="opaque+/=")=JSONObject().put("items",JSONArray().put(JSONObject().put("id","person:run").put("type","PEOPLE").put("status","COMPLETED").put("createdAt",date).put("personRun",run()).put("aiTask",JSONObject.NULL).put("scanBatch",JSONObject.NULL).put("backgroundCohortId",JSONObject.NULL).put("backgroundSummary",JSONObject.NULL))).put("total",40).put("totalPages",2).put("page",page).put("pageSize",20).put("snapshot",snapshot)
    private fun dispatch(action:(RecordedRequest)->MockResponse) {host.dispatcher=object:okhttp3.mockwebserver.Dispatcher() {override fun dispatch(request:RecordedRequest):MockResponse {requests+=request;return action(request)}}}
    private fun waitText(text:String)=rule.waitUntil(10000) {rule.onAllNodesWithText(text,substring=true).fetchSemanticsNodes().isNotEmpty()}
    private fun click(text:String) {val node=rule.onAllNodesWithText(text,substring=false).onLast();if(!node.isDisplayed()) node.performScrollTo();node.performClick()}
    private fun capture(name:String) {
        rule.waitForIdle();android.os.SystemClock.sleep(400)
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val directory=java.io.File(context.getExternalFilesDir(null),"backend-parity-synthetic").apply {mkdirs()}
        java.io.File(directory,"origin.txt").writeText("Synthetic MockWebServer only; no local service or saved account. Origin: ${server.base}\n")
        val bitmap=requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        java.io.File(directory,"$name.png").outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
    }
    @Before fun setup() {
        val cert=HeldCertificate.Builder().addSubjectAlternativeName("127.0.0.1").build()
        val tls=HandshakeCertificates.Builder().heldCertificate(cert).build();val trust=HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        host=MockWebServer().apply {useHttps(tls.sslSocketFactory(),false);start(java.net.InetAddress.getByName("127.0.0.1"),0)}
        server=PhotoTubeServer(InstrumentationRegistry.getInstrumentation().targetContext,host.url("/").newBuilder().host("127.0.0.1").build().toString(),{},OkHttpClient.Builder().sslSocketFactory(trust.sslSocketFactory(),trust.trustManager).build())
    }
    @After fun cleanup() {server.cookies.clear();server.dispose();host.shutdown()}
    @Test fun albumOrderingRemainsServerPagedAndCountsAreNotFabricated()=runBlocking {
        val value=JSONObject().put("id","a").put("name","相册").put("kind","NORMAL").put("sortMode","TAKEN_AT_DESC").put("assetCount",5).put("photoCount",3).put("videoCount",2)
        host.enqueue(json(JSONObject().put("items",JSONArray().put(value)).put("nextCursor","next+/=")))
        val page=AlbumRepository(server).listOrdered("before+/=",AlbumOrder.NAME_DESC,"NORMAL")
        assertEquals("next+/=",page.cursor);assertEquals("3 张照片 · 2 个视频",page.items.single().countLabel)
        val request=host.takeRequest();assertEquals("name_desc",request.requestUrl!!.queryParameter("sort"));assertEquals("before+/=",request.requestUrl!!.queryParameter("cursor"));assertEquals("48",request.requestUrl!!.queryParameter("limit"));assertEquals("NORMAL",request.requestUrl!!.queryParameter("kind"))
        assertNull(host.takeRequest(150,TimeUnit.MILLISECONDS))
        value.remove("photoCount");value.remove("videoCount");assertEquals("5 项",remoteAlbum(value).countLabel)
    }
    @Test fun processingReadsLegacyValuesWithoutClampingOrAutomaticWrites() {
        dispatch {if(it.method=="GET") json("""{"metadataWorkers":12,"backgroundWorkers":3}""") else json(it.body.readUtf8())}
        rule.setContent {PhotoTubeTheme {ProcessingSettingsScreen(SystemRepository(server),{})}}
        waitText("12");capture("processing");assertTrue(requests.all {it.method=="GET"});rule.onNodeWithText("保存").assertIsNotEnabled()
        rule.onNode(hasSetTextAction() and hasText("12")).performTextReplacement("4")
        click("保存");waitText("已保存")
        assertEquals(1,requests.count {it.method=="PUT"})
    }
    @Test fun accelerationIsManualAndDisabledIsAValidResult() {
        dispatch {json(JSONObject().put("state","DISABLED").put("mode","DISABLED").put("message","部署关闭硬解").put("device","/dev/dri/renderD128").put("checkedAt",date).put("driver",JSONObject.NULL).put("testCodec",JSONObject.NULL))}
        rule.setContent {PhotoTubeTheme {AccelerationScreen(SystemRepository(server),{})}}
        rule.waitForIdle();assertTrue(requests.isEmpty());click("检测服务器");waitText("部署已关闭")
        assertEquals(1,requests.size);assertEquals("POST",requests.single().method)
    }
    @Test fun backupCursorFailureRequiresExplicitRefreshAndDoesNotClaimRecoverability() {
        dispatch {request -> if(request.requestUrl!!.queryParameter("cursor")!=null) fail("INVALID_CURSOR",400) else json("""{"availability":"NOT_INITIALIZED","coverage":"REGISTERED_ONLY","checkedAt":null,"incomplete":false,"incompleteReason":"NONE","items":[],"nextCursor":"next"}""")}
        rule.setContent {PhotoTubeTheme {BackupReportsScreen(SystemRepository(server),{})}}
        waitText("备份报告尚未初始化");click("加载更多");waitText("INVALID_CURSOR")
        assertEquals(2,requests.size);click("刷新报告");rule.waitUntil(10000) {requests.size==3};assertNull(requests.last().requestUrl!!.queryParameter("cursor"))
    }
    @Test fun taskFeedPreservesSnapshotAcrossPagesAndDropsItOnlyOnExplicitRefresh() {
        dispatch {request -> if(request.requestUrl!!.queryParameter("page")=="2") fail("INVALID_SNAPSHOT",400) else json(feed())}
        rule.setContent {PhotoTubeTheme {TasksScreen(server,{})}}
        waitText("人物提取 · 测试相册");capture("tasks")
        rule.onNodeWithTag("task-list").performScrollToNode(hasContentDescription("下一页"));rule.onNodeWithContentDescription("下一页").performClick()
        waitText("刷新列表");assertEquals("opaque+/=",requests.last().requestUrl!!.queryParameter("snapshot"));assertEquals(2,requests.size)
        rule.onNodeWithTag("task-list").performScrollToNode(hasText("刷新列表"));rule.onNodeWithText("刷新列表").performClick()
        rule.waitUntil(10000) {requests.size==3};assertNull(requests.last().requestUrl!!.queryParameter("snapshot"));assertEquals("1",requests.last().requestUrl!!.queryParameter("page"))
        rule.onNodeWithTag("task-list").performScrollToNode(hasText("全部任务"));rule.onNodeWithText("全部任务").performClick()
        waitText("人物");rule.onNodeWithText("人物",substring=false).performClick()
        rule.waitUntil(10000) {requests.any {it.requestUrl!!.queryParameter("type")=="PEOPLE"}}
        assertNull(requests.last().requestUrl!!.queryParameter("snapshot"));assertEquals("1",requests.last().requestUrl!!.queryParameter("page"))
        assertTrue(requests.all {it.method=="GET" && it.requestUrl!!.encodedPath=="/api/v1/tasks"})
    }
    @Test fun peoplePageUsesServerTotalsAndCanonicalIdentityAndMergeRequest()=runBlocking {
        val repository=PeopleRepository(server)
        host.enqueue(json(JSONObject().put("items",JSONArray().put(person("canonical"))).put("page",2).put("pageSize",20).put("total",21).put("totalPages",2)))
        val page=repository.page("同名",99,"most_assets",1);assertEquals(2,page.page);assertEquals(21L,page.total)
        val request=host.takeRequest();assertEquals("99",request.requestUrl!!.queryParameter("page"));assertEquals("most_assets",request.requestUrl!!.queryParameter("sort"))
        host.enqueue(json(person("canonical")));assertEquals("canonical",repository.person("merged-old").id);host.takeRequest()
        repeat(2) {host.enqueue(json(person("canonical")));repository.merge("canonical",setOf("old-a","old-b"),"same-operation")
            val merge=host.takeRequest();assertEquals("/api/v1/people/canonical/merge",merge.path);val body=JSONObject(merge.body.readUtf8());assertEquals("same-operation",body.getString("requestId"));assertEquals(2,body.getJSONArray("sourcePersonIds").length())}
    }
    @Test fun assetPeopleEditsPreserveOtherManualAndFilenameEvidence() {
        var manual=setOf("a","b")
        fun associations():JSONObject {val ids=manual+setOf("a","c");return JSONObject().put("items",JSONArray(ids.map {id ->JSONObject().put("person",person(id)).put("sources",JSONArray(buildList {if(id in manual) add("MANUAL");if(id in setOf("a","c")) add("FILENAME")}))}))}
        dispatch {request -> when {
            request.method=="PUT" -> {val ids=JSONObject(request.body.clone().readUtf8()).getJSONArray("personIds");manual=(0 until ids.length()).map(ids::getString).toSet();json(associations())}
            request.requestUrl!!.encodedPath=="/api/v1/people" -> json(JSONObject().put("items",JSONArray(listOf(person("a"),person("b"),person("c"),person("d")))).put("nextCursor",JSONObject.NULL))
            else -> json(associations())
        } }
        val source=RemoteMedia(RemoteAsset("asset","PHOTO","BROWSABLE",date,null,"test.jpg",null,100,100,false,null),server)
        rule.setContent {PhotoTubeTheme {AssetPeoplePanel(source,{},{})}}
        waitText("d · 2 张照片");rule.onNodeWithText("d · 2 张照片 · 1 个视频").performClick()
        rule.waitUntil(10000) {manual.contains("d")};assertEquals(setOf("a","b","d"),manual)
        rule.onNodeWithText("a · 2 张照片 · 1 个视频").performClick()
        rule.waitUntil(10000) {manual==setOf("b","d")};waitText("文件名提取")
        assertTrue(requests.filter {it.method=="PUT"}.all {!JSONObject(it.body.readUtf8()).getJSONArray("personIds").toString().contains("\"c\"")})
    }
    @Test fun extractionConflictPreservesDraftAndNeverStartsAutomatically() {
        dispatch {request ->when {
            request.method=="PUT" -> fail("VERSION_CONFLICT")
            request.requestUrl!!.encodedPath.endsWith("presets") -> json("""{"items":[]}""")
            else -> json(config())
        } }
        rule.setContent {PhotoTubeTheme {PersonExtractionScreen(server,album(),{})}}
        waitText("文件名规则（RE2）");capture("extraction")
        rule.onNode(hasSetTextAction() and hasText("文件名规则（RE2）")).performTextReplacement("(?P<name>changed)")
        click("保存规则");waitText("草稿已保留")
        rule.onNode(hasSetTextAction() and hasText("(?P<name>changed)")).assertExists()
        val body=JSONObject(requests.single {it.method=="PUT"}.body.readUtf8());assertEquals(1,body.getLong("expectedVersion"));assertFalse(body.has("config"))
        assertTrue(requests.none {it.requestUrl!!.encodedPath.endsWith("runs")})
    }
    @Test fun extractionUncertainStartRetainsRequestId() {
        val starts=CopyOnWriteArrayList<String>()
        dispatch {request ->when {
            request.method=="POST" -> {starts+=request.body.clone().readUtf8();if(starts.size==1) fail("UNCERTAIN",500) else json(run())}
            request.requestUrl!!.encodedPath.endsWith("presets") -> json("""{"items":[]}""")
            request.requestUrl!!.encodedPath.contains("person-extraction-runs/") -> json(run())
            else -> json(config())
        } }
        rule.setContent {PhotoTubeTheme {PersonExtractionScreen(server,album(),{})}}
        waitText("文件名规则（RE2）");click("开始提取");waitText("提取尚未处理的媒体？");click("开始提取");waitText("UNCERTAIN");click("重试本次请求")
        waitText("人物提取任务");assertEquals(2,starts.size);assertEquals(starts[0],starts[1])
        assertEquals(1,JSONObject(starts[0]).getLong("expectedVersion"))
    }
    @Test fun retryFailedReusesUncertainRequestAndAllowsNewIntentAfterSuccess() {
        val attempts=CopyOnWriteArrayList<String>()
        dispatch {request ->attempts+=request.body.clone().readUtf8();if(attempts.size==1) fail("UNCERTAIN",500) else json("""{"metadataTasks":0,"thumbnailTasks":0,"parentJobId":null}""")}
        rule.setContent {PhotoTubeTheme {RetryFailedScreen(AlbumRepository(server),album(),{})}}
        click("重试失败任务");waitText("UNCERTAIN");click("重试本次请求");waitText("当前无失败任务")
        assertEquals(attempts[0],attempts[1]);click("再次检查并重试");rule.waitUntil(10000) {attempts.size==3};assertNotEquals(attempts[1],attempts[2])
    }
    @Test fun aiWhitelistUsesWholeNamesAndKeepsSuccessfulLabelsWhenPreviewOmitted()=runBlocking {
        assertEquals(listOf("Cat,Dog","猫"),allowedTagLines("Cat,Dog\n猫"))
        assertTrue(runCatching {allowedTagLines("a\n\nb")}.isFailure)
        assertTrue(runCatching {allowedTagLines("a".repeat(121))}.isFailure)
        host.enqueue(json("""{"items":[{"assetId":"sample","labels":["Cat,Dog"],"error":null,"rawResponse":null,"elapsedMs":1,"previewDataUrl":null,"diagnostic":null,"warning":{"code":"PREVIEW_OMITTED","message":"预览已省略"}}]}"""))
        val result=AlbumAiSamples(server).analyze("album",listOf("sample"),"","",3,listOf("Cat,Dog"))
        assertEquals(listOf("Cat,Dog"),result.single().labels);assertNull(result.single().error);assertEquals("预览已省略",result.single().warning)
        assertEquals("Cat,Dog",JSONObject(host.takeRequest().body.readUtf8()).getJSONArray("aiAllowedTags").getString(0))
    }
    @Test fun failureCoverageCannotFabricateAssetLink() {
        dispatch {json("""{"coverage":"PARTIAL","items":[{"id":"failure","assetId":null,"createdAt":"$date","diagnostic":{"stage":"AI_REQUEST","code":"PROVIDER_UNAVAILABLE","message":"供应商不可用"}}],"nextCursor":null}""")}
        rule.setContent {PhotoTubeTheme {AiFailuresScreen(server,"run",{})}}
        waitText("仅含升级后部分记录");rule.onNodeWithText("查看文件").assertDoesNotExist();rule.onNodeWithText("该文件当前不可查看").assertExists()
    }
    @Test fun peopleLibraryReadsServerPageAndRefreshesAfterSearchWithoutWrites() {
        dispatch {request ->json(JSONObject().put("items",JSONArray(listOf(person("p1","林晓"),person("p2","周远"),person("p3","陈晨"))))
            .put("total",3).put("totalPages",1).put("page",1).put("pageSize",20))}
        rule.setContent {PhotoTubeTheme {PeopleScreen(server,{},{})}}
        waitText("林晓");capture("people")
        rule.onNode(hasSetTextAction() and hasText("搜索人物")).performTextReplacement("林")
        rule.waitUntil(10000) {requests.any {it.requestUrl!!.queryParameter("q")=="林"}}
        rule.onNodeWithText("最新",substring=false).performClick();waitText("姓名升序");rule.onNodeWithText("姓名升序").performClick()
        rule.waitUntil(10000) {requests.any {it.requestUrl!!.queryParameter("sort")=="name_asc"}}
        assertEquals("林",requests.last().requestUrl!!.queryParameter("q"));assertEquals("1",requests.last().requestUrl!!.queryParameter("page"))
        assertTrue(requests.all {it.method=="GET" && it.requestUrl!!.encodedPath=="/api/v1/people/page"})
    }

    @Test fun refreshButtonBecomesEnabledAfterTheFirstRead() {
        dispatch {json(feed())}
        rule.setContent {PhotoTubeTheme {TasksScreen(server,{})}}
        waitText("人物提取 · 测试相册")
        rule.waitUntil(5000) {rule.onAllNodes(hasContentDescription("刷新") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        val before=requests.size
        rule.onNodeWithContentDescription("刷新").performClick()
        rule.waitUntil(5000) {requests.size>before}
    }

}
