package com.example.domain

enum class CompatibilityVerdict {
    CONVERTIBLE_NATIVE,
    CONVERTIBLE_CROSS_PLATFORM,
    CONVERTIBLE_WITH_MODS,
    AI_REBUILD_ANDROID,
    NOT_CONVERTIBLE,
}

enum class ProjectStack {
    NATIVE_ANDROID,
    FLUTTER,
    REACT_NATIVE,
    CAPACITOR_CORDOVA,
    WEB_APP,
    PYTHON_MOBILE,
    IOS_ONLY,
    ANDROID_LIBRARY_ONLY,
    BACKEND_OR_CLI,
    DOCS_OR_EMPTY,
    UNSUPPORTED,
}

data class BilingualText(
    val ar: String,
    val en: String,
) {
    fun get(isArabic: Boolean): String = if (isArabic) ar else en
}

data class DetectedAndroidSpecs(
    val applicationId: String? = null,
    val minSdk: String? = null,
    val targetSdk: String? = null,
    val compileSdk: String? = null,
    val buildSystem: String = "Gradle",
    val hasGradleWrapper: Boolean = false,
    val usesKotlin: Boolean = false,
    val usesCompose: Boolean = false,
    val javaVersion: String = "17",
)

data class ReleaseApkAsset(
    val name: String,
    val tagName: String,
    val sizeBytes: Long,
    val downloadCount: Int,
    val downloadUrl: String,
    val releaseHtmlUrl: String,
)

data class InspectionResult(
    val owner: String,
    val repo: String,
    val fullName: String,
    val htmlUrl: String,
    val description: String,
    val avatarUrl: String?,
    val defaultBranch: String,
    val stars: Int,
    val primaryLanguage: String?,
    val verdict: CompatibilityVerdict,
    val stack: ProjectStack,
    val reasons: List<BilingualText>,
    val adaptationSteps: List<BilingualText> = emptyList(),
    val detectedFiles: List<String>,
    val androidSpecs: DetectedAndroidSpecs?,
    val releaseApks: List<ReleaseApkAsset>,
    val existingWorkflows: List<String>,
    val generatedWorkflowYaml: String?,
    val toolHowItWorks: BilingualText? = null,
    val generatedAppTitle: String? = null,
    val generatedKotlinCode: String? = null,
    val generatedUsesInternet: Boolean = false,
    val aiGenerationError: String? = null,
    val sourceContextSnippet: String? = null,
    val inspectedAtMillis: Long = System.currentTimeMillis(),
) {
    val canConvert: Boolean
        get() = verdict != CompatibilityVerdict.NOT_CONVERTIBLE
}

enum class CloudBuildPhase {
    IDLE,
    FORKING,
    CONFIGURING_WORKFLOW,
    TRIGGERING,
    QUEUED,
    IN_PROGRESS,
    COMPLETED_SUCCESS,
    COMPLETED_FAILURE,
    ERROR,
}

data class CloudBuildState(
    val phase: CloudBuildPhase = CloudBuildPhase.IDLE,
    val targetOwner: String? = null,
    val targetRepo: String? = null,
    val runId: Long? = null,
    val runHtmlUrl: String? = null,
    val artifactName: String? = null,
    val artifactDownloadUrl: String? = null,
    val artifactSizeBytes: Long = 0L,
    val errorMessage: String? = null,
)
