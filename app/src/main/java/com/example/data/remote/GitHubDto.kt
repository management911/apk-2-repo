package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GitHubOwnerDto(
    val login: String,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubLicenseDto(
    val key: String? = null,
    val name: String? = null,
    @Json(name = "spdx_id") val spdxId: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubRepoDto(
    val id: Long,
    val name: String,
    @Json(name = "full_name") val fullName: String,
    val description: String? = null,
    @Json(name = "html_url") val htmlUrl: String,
    @Json(name = "default_branch") val defaultBranch: String = "main",
    @Json(name = "stargazers_count") val stargazersCount: Int = 0,
    @Json(name = "forks_count") val forksCount: Int = 0,
    val language: String? = null,
    @Json(name = "private") val isPrivate: Boolean = false,
    val archived: Boolean = false,
    val size: Int = 0,
    val owner: GitHubOwnerDto,
    val license: GitHubLicenseDto? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubTreeNodeDto(
    val path: String,
    val type: String, // "blob" or "tree"
    val size: Long? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubTreeResponseDto(
    val sha: String,
    val truncated: Boolean = false,
    val tree: List<GitHubTreeNodeDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GitHubContentDto(
    val name: String,
    val path: String,
    val sha: String? = null,
    val size: Long = 0,
    val type: String,
    val content: String? = null,
    val encoding: String? = null,
    @Json(name = "download_url") val downloadUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseAssetDto(
    val id: Long,
    val name: String,
    val size: Long,
    @Json(name = "download_count") val downloadCount: Int = 0,
    @Json(name = "browser_download_url") val browserDownloadUrl: String,
    @Json(name = "content_type") val contentType: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    val id: Long,
    @Json(name = "tag_name") val tagName: String,
    val name: String? = null,
    @Json(name = "html_url") val htmlUrl: String,
    @Json(name = "published_at") val publishedAt: String? = null,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAssetDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GitHubUserDto(
    val login: String,
    val name: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class PutFileRequestDto(
    val message: String,
    val content: String, // Base64 encoded
    val branch: String? = null,
    val sha: String? = null,
)

@JsonClass(generateAdapter = true)
data class PutFileResponseDto(
    val content: GitHubContentDto? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowDto(
    val id: Long,
    val name: String,
    val path: String,
    val state: String,
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowsResponseDto(
    @Json(name = "total_count") val totalCount: Int = 0,
    val workflows: List<GitHubWorkflowDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class WorkflowDispatchRequestDto(
    val ref: String,
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunDto(
    val id: Long,
    val name: String? = null,
    val status: String, // queued, in_progress, completed
    val conclusion: String? = null, // success, failure, cancelled
    @Json(name = "html_url") val htmlUrl: String,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunsResponseDto(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "workflow_runs") val workflowRuns: List<GitHubWorkflowRunDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GitHubArtifactDto(
    val id: Long,
    val name: String,
    @Json(name = "size_in_bytes") val sizeInBytes: Long = 0,
    @Json(name = "archive_download_url") val archiveDownloadUrl: String,
    val expired: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class GitHubArtifactsResponseDto(
    @Json(name = "total_count") val totalCount: Int = 0,
    val artifacts: List<GitHubArtifactDto> = emptyList(),
)
