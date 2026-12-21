package com.maxrave.data.repository

import com.maxrave.domain.data.model.update.UpdateData
import com.maxrave.domain.repository.UpdateRepository
import com.maxrave.domain.utils.Resource
import com.maxrave.kotlinytmusicscraper.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

internal class UpdateRepositoryImpl(
    private val youTube: YouTube,
) : UpdateRepository {
    override fun checkForGithubReleaseUpdate(): Flow<Resource<UpdateData>> =
        flow {
            val githubResult = youTube.checkForGithubReleaseUpdate()
            if (githubResult.isSuccess) {
                val response = githubResult.getOrThrow()
                val apks = response.assets?.filterNotNull()?.filter {
                    it.name?.endsWith(".apk", ignoreCase = true) == true
                }.orEmpty()
                val arm64Asset = apks.firstOrNull { asset ->
                    val name = asset.name?.lowercase() ?: ""
                    name.contains("arm64") || name.contains("aarch64")
                }
                val universalAsset = apks.firstOrNull { asset ->
                    val name = asset.name?.lowercase() ?: ""
                    name.contains("universal") || (!name.contains("arm64") && !name.contains("armeabi") && !name.contains("x86"))
                } ?: apks.firstOrNull()
                val apkAsset = arm64Asset ?: universalAsset
                val tagName = response.tagName ?: ""
                val cleanTag = if (tagName.startsWith("v")) tagName else "v$tagName"
                val cleanVer = cleanTag.removePrefix("v")
                val fallbackDownloadUrl = "https://github.com/pritam-79/PRVN-Music/releases/download/$cleanTag/PRVN-Music-$cleanVer-Android-Universal.apk"

                emit(
                    Resource.Success(
                        UpdateData(
                            tagName = tagName,
                            releaseTime = response.publishedAt ?: "",
                            body = response.body ?: "",
                            downloadUrl = apkAsset?.browserDownloadUrl ?: fallbackDownloadUrl,
                            size = apkAsset?.size?.toLong(),
                            arm64Url = arm64Asset?.browserDownloadUrl,
                            arm64Size = arm64Asset?.size?.toLong(),
                            universalUrl = universalAsset?.browserDownloadUrl,
                            universalSize = universalAsset?.size?.toLong(),
                        ),
                    ),
                )
            } else {
                val rawResult = youTube.checkForRawUpdateJson()
                if (rawResult.isSuccess) {
                    val raw = rawResult.getOrThrow()
                    emit(
                        Resource.Success(
                            UpdateData(
                                tagName = "v${raw.versionName.removePrefix("v")}",
                                releaseTime = null,
                                body = raw.releaseNotes,
                                downloadUrl = raw.downloadUrl.takeIf { it.isNotBlank() },
                                size = raw.size,
                                versionCode = raw.versionCode.takeIf { it > 0 },
                                sha256 = raw.sha256,
                                arm64Url = raw.arm64Url,
                                arm64Size = raw.arm64Size,
                                arm64Sha256 = raw.arm64Sha256,
                                universalUrl = raw.universalUrl,
                                universalSize = raw.universalSize,
                                universalSha256 = raw.universalSha256,
                            ),
                        ),
                    )
                } else {
                    emit(Resource.Error(githubResult.exceptionOrNull()?.localizedMessage ?: "Unknown error"))
                }
            }
        }.flowOn(Dispatchers.IO)

    override fun checkForFdroidUpdate(): Flow<Resource<UpdateData>> =
        flow {
            youTube
                .checkForFdroidUpdate()
                .onSuccess { response ->
                    val latestVersion = response.packages.maxBy { it.versionCode }
                    emit(
                        Resource.Success(
                            UpdateData(
                                tagName = latestVersion.versionName,
                                releaseTime = null,
                                body =
                                    $$"""
                                    ### Update via F-Droid, changelogs: 
                                    - https://github.com/pritam-79/PRVN-Music/releases/tag/v$${latestVersion.versionName}
                                    """.trimIndent(),
                            ),
                        ),
                    )
                }.onFailure {
                    emit(Resource.Error<UpdateData>(it.localizedMessage ?: "Unknown error"))
                }
        }.flowOn(Dispatchers.IO)

    override fun getFdroidSigningKeys(): Flow<Resource<List<String>>> =
        flow {
            youTube
                .getFdroidSigningKeys()
                .onSuccess { emit(Resource.Success(it)) }
                .onFailure { emit(Resource.Error<List<String>>(it.localizedMessage ?: "Unknown error")) }
        }.flowOn(Dispatchers.IO)
}