package com.yunai.phototube

import org.json.JSONArray
import org.json.JSONObject

internal fun taskFeedFixture(ai:JSONArray,page:Int=1,pages:Int=1):JSONObject {
    val rows=JSONArray((0 until ai.length()).map {index ->val task=ai.getJSONObject(index);val run=task.getJSONObject("run")
        JSONObject().put("id","ai:${run.getString("id")}").put("type","AI")
            .put("status",when(run.getString("state")) {"PENDING","PAUSED","RUNNING"->"ACTIVE";"FAILED"->"FAILED";else->"COMPLETED"})
            .put("createdAt",run.getString("createdAt")).put("aiTask",task).put("scanBatch",JSONObject.NULL)
            .put("personRun",JSONObject.NULL).put("backgroundSummary",JSONObject.NULL).put("backgroundCohortId",JSONObject.NULL)
    })
    return JSONObject().put("items",rows).put("total",if(rows.length()==0) 0 else (pages-1)*20+rows.length())
        .put("totalPages",if(rows.length()==0) 0 else pages).put("page",page).put("pageSize",20).put("snapshot","test-snapshot")
}
