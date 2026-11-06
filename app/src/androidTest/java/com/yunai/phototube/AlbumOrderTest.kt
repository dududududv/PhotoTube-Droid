package com.yunai.phototube

import com.yunai.phototube.data.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AlbumOrderTest {
    @Test fun missingMediaCountsRemainUnknownRatherThanInventingPhotoCount() {
        val album=RemoteAlbum("a","相册","NORMAL","TAKEN_AT_DESC",12,null,.5f,.5f,JSONObject())
        assertEquals("12 项",album.countLabel)
        album.raw.put("photoCount",8).put("videoCount",4)
        assertEquals("8 张照片 · 4 个视频",album.countLabel)
    }
}
