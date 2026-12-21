package com.maxrave.kotlinytmusicscraper.models.simpmusic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RawUpdateResponse(
    @SerialName("versionName")
    val versionName: String = "",
    @SerialName("versionCode")
    val versionCode: Int = 0,
    @SerialName("minimumVersionCode")
    val minimumVersionCode: Int = 1,
    @SerialName("downloadUrl")
    val downloadUrl: String = "",
    @SerialName("size")
    val size: Long? = null,
    @SerialName("sha256")
    val sha256: String? = null,
    @SerialName("arm64Url")
    val arm64Url: String? = null,
    @SerialName("arm64Size")
    val arm64Size: Long? = null,
    @SerialName("arm64Sha256")
    val arm64Sha256: String? = null,
    @SerialName("universalUrl")
    val universalUrl: String? = null,
    @SerialName("universalSize")
    val universalSize: Long? = null,
    @SerialName("universalSha256")
    val universalSha256: String? = null,
    @SerialName("releaseNotes")
    val releaseNotes: String = "",
    @SerialName("forceUpdate")
    val forceUpdate: Boolean = false,
)
