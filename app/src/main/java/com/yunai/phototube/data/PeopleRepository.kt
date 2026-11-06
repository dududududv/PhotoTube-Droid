package com.yunai.phototube.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.*

internal data class RemotePerson(val raw:JSONObject) {
    val id get()=raw.getString("id")
    val name get()=raw.getString("name")
    val countLabel get()="${raw.getLong("photoCount")} 张照片 · ${raw.getLong("videoCount")} 个视频"
    val cover get()=raw.optJSONObject("cover")?.let {RemoteAsset(it.getString("id"),it.getString("kind"),"BROWSABLE","1970-01-01T00:00:00Z",null,it.getString("fileName"),it.nullString("contentHash"),null,null,false,null)}
}
internal data class AssetPerson(val person:RemotePerson,val sources:Set<String>)
internal data class PersonNumberPage(val items:List<RemotePerson>,val total:Long,val totalPages:Int,val page:Int)
internal fun assetPeople(value:JSONObject):List<AssetPerson> {
    val rows=value.getJSONArray("items")
    return (0 until rows.length()).map {rows.getJSONObject(it).let {row ->
        val sources=row.getJSONArray("sources")
        AssetPerson(RemotePerson(row.getJSONObject("person")),(0 until sources.length()).map(sources::getString).toSet())
    } }
}
internal fun manualPersonIds(people:List<AssetPerson>)=people.filter {"MANUAL" in it.sources}.map {it.person.id}.toSet()
internal interface PeopleEndpoints {
    @GET("people") suspend fun list(@Query("q") q:String?,@Query("cursor") cursor:String?,@Query("limit") limit:Int=100):Response<ResponseBody>
    @GET("people/page") suspend fun page(@Query("q") q:String?,@Query("page") page:Int,@Query("pageSize") pageSize:Int=20,@Query("sort") sort:String,@Query("minAssetCount") minimum:Int):Response<ResponseBody>
    @POST("people") suspend fun create(@Body body:RequestBody):Response<ResponseBody>
    @GET("people/{id}") suspend fun person(@Path("id") id:String):Response<ResponseBody>
    @PATCH("people/{id}") suspend fun rename(@Path("id") id:String,@Body body:RequestBody):Response<ResponseBody>
    @POST("people/{id}/merge") suspend fun merge(@Path("id") id:String,@Body body:RequestBody):Response<ResponseBody>
    @GET("people/{id}/assets") suspend fun assets(@Path("id") id:String,@Query("cursor") cursor:String?,@Query("limit") limit:Int=100):Response<ResponseBody>
    @GET("assets/{id}/people") suspend fun assetPeople(@Path("id") id:String):Response<ResponseBody>
    @PUT("assets/{id}/people") suspend fun setPeople(@Path("id") id:String,@Body body:RequestBody):Response<ResponseBody>
    @GET("person-extraction-presets") suspend fun presets():Response<ResponseBody>
    @GET("albums/{id}/person-extraction") suspend fun config(@Path("id") id:String):Response<ResponseBody>
    @PUT("albums/{id}/person-extraction") suspend fun saveConfig(@Path("id") id:String,@Body body:RequestBody):Response<ResponseBody>
    @POST("albums/{id}/person-extraction-preview") suspend fun preview(@Path("id") id:String,@Body body:RequestBody):Response<ResponseBody>
    @GET("albums/{id}/person-extraction-runs") suspend fun runs(@Path("id") id:String,@Query("cursor") cursor:String?,@Query("limit") limit:Int=20):Response<ResponseBody>
    @POST("albums/{id}/person-extraction-runs") suspend fun start(@Path("id") id:String,@Body body:RequestBody):Response<ResponseBody>
    @GET("person-extraction-runs/{id}") suspend fun run(@Path("id") id:String):Response<ResponseBody>
    @POST("person-extraction-runs/{id}/cancel") suspend fun cancel(@Path("id") id:String):Response<ResponseBody>
}
internal class PeopleRepository(val server:PhotoTubeServer) {
    private val api=Retrofit.Builder().baseUrl("${server.base}/api/v1/")
        .client(server.client.newBuilder().retryOnConnectionFailure(false).build()).build().create(PeopleEndpoints::class.java)
    private fun JSONObject.body()=toString().toRequestBody("application/json".toMediaType())
    private fun personName(name:String):RequestBody {
        val value=name.trim();require(value.codePointCount(0,value.length) in 1..120)
        return JSONObject().put("name",value).body()
    }
    suspend fun list(query:String,cursor:String?):AlbumPage<RemotePerson> {
        val value=api.list(query.ifEmpty {null},cursor).json();val rows=value.getJSONArray("items")
        return AlbumPage((0 until rows.length()).map {RemotePerson(rows.getJSONObject(it))},value.nullString("nextCursor"))
    }
    suspend fun page(query:String,page:Int,sort:String,minimum:Int):PersonNumberPage {
        val value=api.page(query.ifEmpty {null},page,sort=sort,minimum=minimum).json();val rows=value.getJSONArray("items")
        return PersonNumberPage((0 until rows.length()).map {RemotePerson(rows.getJSONObject(it))},value.getLong("total"),value.getInt("totalPages"),value.getInt("page"))
    }
    suspend fun person(id:String)=RemotePerson(api.person(id).json())
    suspend fun create(name:String)=RemotePerson(api.create(personName(name)).json())
    suspend fun rename(id:String,name:String)=RemotePerson(api.rename(id,personName(name)).json())
    suspend fun merge(target:String,sources:Set<String>,requestId:String):RemotePerson {
        require(sources.size in 1..50 && target !in sources)
        return RemotePerson(api.merge(target,JSONObject().put("sourcePersonIds",JSONArray(sources.toList())).put("requestId",requestId).body()).json())
    }
    suspend fun assets(id:String,cursor:String?):AlbumPage<RemoteAsset> {
        val value=api.assets(id,cursor).json();val rows=value.getJSONArray("items")
        return AlbumPage((0 until rows.length()).map {remoteAsset(rows.getJSONObject(it))},value.nullString("nextCursor"))
    }
    suspend fun assetPeople(id:String)=assetPeople(api.assetPeople(id).json())
    suspend fun setPeople(id:String,manualIds:Set<String>):List<AssetPerson> {
        require(manualIds.size<=50)
        return assetPeople(api.setPeople(id,JSONObject().put("personIds",JSONArray(manualIds.toList())).body()).json())
    }
    suspend fun presets():List<JSONObject> {val rows=api.presets().json().getJSONArray("items");return (0 until rows.length()).map(rows::getJSONObject)}
    suspend fun config(id:String)=api.config(id).json()
    suspend fun saveConfig(id:String,draft:JSONObject,expectedVersion:Long)=api.saveConfig(id,JSONObject(draft.toString()).put("expectedVersion",expectedVersion).body()).json()
    suspend fun preview(id:String,draft:JSONObject)=api.preview(id,JSONObject().put("config",draft).put("limit",20).body()).json()
    suspend fun start(id:String,mode:String,version:Long,requestId:String)=api.start(id,JSONObject().put("mode",mode).put("expectedVersion",version).put("requestId",requestId).body()).json()
    suspend fun run(id:String)=api.run(id).json()
    suspend fun cancel(id:String)=api.cancel(id).json()
    suspend fun runs(id:String,cursor:String?):AlbumPage<JSONObject> {
        val value=api.runs(id,cursor).json();val rows=value.getJSONArray("items")
        return AlbumPage((0 until rows.length()).map(rows::getJSONObject),value.nullString("nextCursor"))
    }
}
