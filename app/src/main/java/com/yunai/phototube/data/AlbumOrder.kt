package com.yunai.phototube.data

/** Server ordering is applied before keyset pagination. Member sortMode is independent. */
internal enum class AlbumOrder(val label: String, val wire: String) {
    DEFAULT("最近创建", "created_desc"), UPDATED("最近更新", "updated_desc"),
    NAME("名称升序", "name_asc"), NAME_DESC("名称降序", "name_desc")
}
