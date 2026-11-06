package com.yunai.phototube.data

import org.json.JSONObject

internal fun JSONObject.allowedTagNames(): List<String> = optJSONArray("aiAllowedTags")?.let { rows ->
    (0 until rows.length()).map(rows::getString)
}.orEmpty()

/** One UI line per name; commas remain part of a name. Let the server normalize spelling. */
internal fun allowedTagLines(text:String):List<String> {
    val names=if(text.isEmpty()) emptyList() else text.split('\n')
    validateAllowedTags(names)
    return names
}

internal fun validateAllowedTags(names:List<String>) {
    require(names.size<=100) {"最多 100 个标签"}
    require(names.all {it.codePointCount(0,it.length) in 1..120 && it.trim().isNotEmpty() && it.none {c -> c.code<32 || c.code==127}}) {"每行一个标签，每个 1–120 字符；不能有空行或控制字符"}
}
