package com.maxrave.domain.data.model.update

data class UpdateData(
    val tagName: String,
    val releaseTime: String?,
    val body: String,
    val downloadUrl: String? = null,
    val size: Long? = null,
    val versionCode: Int? = null,
    val sha256: String? = null,
    val arm64Url: String? = null,
    val arm64Size: Long? = null,
    val arm64Sha256: String? = null,
    val universalUrl: String? = null,
    val universalSize: Long? = null,
    val universalSha256: String? = null,
)
