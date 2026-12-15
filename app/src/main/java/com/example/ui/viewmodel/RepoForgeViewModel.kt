package com.example.ui.viewmodel

import android.app.Application
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsStore
import com.example.data.local.UserSettings
import com.example.data.remote.NetworkClient
import com.example.data.repository.InspectionStep
import com.example.data.repository.RepoError
import com.example.data.repository.RepoInspectorRepository
import com.example.domain.CloudBuildPhase
import com.example.domain.CloudBuildState
import com.example.domain.CompatibilityVerdict
import com.example.domain.InspectionResult
import com.example.util.AndroidProjectExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface InspectionUiState {
    data object Idle : InspectionUiState
    data class Loading(val step: InspectionStep) : InspectionUiState
    data class Success(val result: InspectionResult) : InspectionUiState
    data class Error(val error: RepoError) : InspectionUiState
}

sealed interface TokenVerifyState {
    data object Idle : TokenVerifyState
    data object Verifying : TokenVerifyState
    data class Verified(val username: String) : TokenVerifyState
    data class Failed(val reason: String) : TokenVerifyState
}

data class RepoForgeUiState(
    val repoUrlInput: String = "",
    val inspectionState: InspectionUiState = InspectionUiState.Idle,
    val selectedResult: InspectionResult? = null,
    val history: List<InspectionResult> = emptyList(),
    val settings: UserSettings = UserSettings(),
    val cloudBuildState: CloudBuildState = CloudBuildState(),
    val tokenVerifyState: TokenVerifyState = TokenVerifyState.Idle,
    val isDownloadingArtifact: Boolean = false,
    val isRetryingAi: Boolean = false,
    val isExportingProject: Boolean = false,
    val downloadedApkPath: String? = null,
    val downloadedApkFile: File? = null,
    val exportedProjectPath: String? = null,
    val exportedProjectZipFile: File? = null,
    val userMessage: String? = null,
)

class RepoForgeViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = RepoInspectorRepository(
        historyDao = database.historyDao(),
        appContext = application.applicationContext,
    )
    private val settingsStore = SettingsStore(application)

    private val _uiState = MutableStateFlow(RepoForgeUiState())
    val uiState: StateFlow<RepoForgeUiState> = _uiState.asStateFlow()

    private var buildPollingJob: Job? = null

    init {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            repository.historyFlow.collect { history ->
                _uiState.update { it.copy(history = history) }
            }
        }
    }

    fun onUrlInputChanged(value: String) {
        _uiState.update { it.copy(repoUrlInput = value) }
    }

    fun clearUrlInput() {
        _uiState.update {
            it.copy(
                repoUrlInput = "",
                inspectionState = InspectionUiState.Idle,
            )
        }
    }

    fun inspectRepository(urlOverride: String? = null, onSuccessOpen: ((InspectionResult) -> Unit)? = null) {
        val targetUrl = (urlOverride ?: _uiState.value.repoUrlInput).trim()
        if (urlOverride != null) {
            _uiState.update { it.copy(repoUrlInput = urlOverride) }
        }

        buildPollingJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    inspectionState = InspectionUiState.Loading(InspectionStep.PARSING_URL),
                    cloudBuildState = CloudBuildState(),
                    downloadedApkPath = null,
                    downloadedApkFile = null,
                    exportedProjectPath = null,
                    exportedProjectZipFile = null,
                )
            }

            val settings = _uiState.value.settings
            val result = repository.inspectRepository(targetUrl, settings.githubToken) { step ->
                _uiState.update { it.copy(inspectionState = InspectionUiState.Loading(step)) }
            }

            result.fold(
                onSuccess = { inspection ->
                    val currentSettings = _uiState.value.settings
                    val isAr = currentSettings.languageCode == "ar"
                    val summaryMsg = when (inspection.verdict) {
                        CompatibilityVerdict.CONVERTIBLE_NATIVE,
                        CompatibilityVerdict.CONVERTIBLE_CROSS_PLATFORM ->
                            if (isAr) "المشروع قابل للتحويل والتعديل إلى APK" else "Project is convertible to APK"
                        CompatibilityVerdict.CONVERTIBLE_WITH_MODS ->
                            if (isAr) "يمكن التحويل مع تعديل بسيط في الكود" else "Convertible with minor code modifications"
                        CompatibilityVerdict.AI_REBUILD_ANDROID ->
                            if (isAr) "تم فحص الكود وتصميم تطبيق أندرويد مماثل" else "Code analyzed & equivalent Android app built"
                        CompatibilityVerdict.NOT_CONVERTIBLE ->
                            if (isAr) "لا يمكن تحويل هذا المشروع إلى ملف APK" else "Cannot be converted to APK"
                    }
                    _uiState.update {
                        it.copy(
                            inspectionState = InspectionUiState.Success(inspection),
                            selectedResult = inspection,
                            userMessage = summaryMsg,
                        )
                    }
                    onSuccessOpen?.invoke(inspection)

                    if (
                        currentSettings.autoBuildAndExportApk &&
                        currentSettings.githubToken.isNotBlank() &&
                        inspection.canConvert &&
                        inspection.generatedWorkflowYaml != null
                    ) {
                        startCloudBuild(inspection)
                    }
                },
                onFailure = { throwable ->
                    val repoErr = (throwable as? RepoError)
                        ?: RepoError.Network(throwable.message)
                    _uiState.update {
                        it.copy(inspectionState = InspectionUiState.Error(repoErr))
                    }
                },
            )
        }
    }

    fun selectResult(fullName: String): InspectionResult? {
        val current = _uiState.value.selectedResult?.takeIf { it.fullName == fullName }
            ?: _uiState.value.history.firstOrNull { it.fullName == fullName }
        if (current != null) {
            buildPollingJob?.cancel()
            _uiState.update {
                it.copy(
                    selectedResult = current,
                    cloudBuildState = CloudBuildState(),
                    downloadedApkPath = null,
                    downloadedApkFile = null,
                    exportedProjectPath = null,
                    exportedProjectZipFile = null,
                )
            }
        }
        return current
    }

    fun retryAiGeneration(inspection: InspectionResult) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRetryingAi = true) }
            val updated = repository.retryAiToolGeneration(inspection)
            _uiState.update { state ->
                state.copy(
                    isRetryingAi = false,
                    selectedResult = updated,
                    inspectionState = InspectionUiState.Success(updated),
                    userMessage = updated.aiGenerationError,
                )
            }
            val currentSettings = _uiState.value.settings
            if (
                currentSettings.autoBuildAndExportApk &&
                currentSettings.githubToken.isNotBlank() &&
                updated.canConvert &&
                updated.generatedWorkflowYaml != null
            ) {
                startCloudBuild(updated)
            }
        }
    }

    fun deleteHistoryItem(fullName: String) {
        viewModelScope.launch {
            repository.deleteHistoryItem(fullName)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun setLanguage(languageCode: String) {
        viewModelScope.launch {
            settingsStore.setLanguage(languageCode)
        }
    }

    fun setAutoBuildAndExportApk(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoBuildAndExportApk(enabled)
        }
    }

    fun verifyAndSaveToken(rawToken: String) {
        val cleaned = rawToken.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(tokenVerifyState = TokenVerifyState.Verifying) }
            repository.verifyToken(cleaned).fold(
                onSuccess = { user ->
                    settingsStore.saveGitHubAuth(cleaned, user.login)
                    _uiState.update {
                        it.copy(tokenVerifyState = TokenVerifyState.Verified(user.login))
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(tokenVerifyState = TokenVerifyState.Failed(err.message ?: "Error"))
                    }
                },
            )
        }
    }

    fun removeToken() {
        viewModelScope.launch {
            settingsStore.clearGitHubAuth()
            _uiState.update { it.copy(tokenVerifyState = TokenVerifyState.Idle) }
        }
    }

    fun startCloudBuild(inspection: InspectionResult) {
        val settings = _uiState.value.settings
        if (settings.githubToken.isBlank()) return

        buildPollingJob?.cancel()
        buildPollingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadedApkPath = null,
                    downloadedApkFile = null,
                )
            }

            val finalInitial = repository.startCloudBuild(
                inspection = inspection,
                token = settings.githubToken,
                currentUsername = settings.githubUsername,
            ) { phaseState ->
                _uiState.update { it.copy(cloudBuildState = phaseState) }
            }

            _uiState.update { it.copy(cloudBuildState = finalInitial) }

            // Poll GitHub Actions until build completes or errors
            var current = finalInitial
            var attempts = 0
            while (
                (current.phase == CloudBuildPhase.QUEUED || current.phase == CloudBuildPhase.IN_PROGRESS) &&
                attempts < 40
            ) {
                delay(6000)
                attempts++
                val owner = current.targetOwner ?: break
                val repo = current.targetRepo ?: break
                val auth = NetworkClient.formatAuthHeader(settings.githubToken) ?: break
                current = repository.fetchLatestRunState(owner, repo, auth)
                _uiState.update { it.copy(cloudBuildState = current) }
            }

            if (
                current.phase == CloudBuildPhase.COMPLETED_SUCCESS &&
                current.artifactDownloadUrl != null
            ) {
                downloadBuiltArtifactApk()
            }
        }
    }

    fun refreshCloudBuildStatus() {
        val current = _uiState.value.cloudBuildState
        val owner = current.targetOwner ?: return
        val repo = current.targetRepo ?: return
        val auth = NetworkClient.formatAuthHeader(_uiState.value.settings.githubToken) ?: return

        viewModelScope.launch {
            val refreshed = repository.fetchLatestRunState(owner, repo, auth)
            _uiState.update { it.copy(cloudBuildState = refreshed) }
            if (
                refreshed.phase == CloudBuildPhase.COMPLETED_SUCCESS &&
                refreshed.artifactDownloadUrl != null &&
                _uiState.value.downloadedApkFile == null &&
                !_uiState.value.isDownloadingArtifact
            ) {
                downloadBuiltArtifactApk()
            }
        }
    }

    fun downloadBuiltArtifactApk() {
        val artifactUrl = _uiState.value.cloudBuildState.artifactDownloadUrl ?: return
        val token = _uiState.value.settings.githubToken
        if (token.isBlank() || _uiState.value.isDownloadingArtifact) return

        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingArtifact = true) }
            val cacheDir = File(getApplication<Application>().cacheDir, "apks").apply { mkdirs() }
            val result = repository.downloadAndExtractApkFromArtifact(artifactUrl, token, cacheDir)
            result.fold(
                onSuccess = { apkFile ->
                    val savedLabel = saveApkToDownloads(apkFile)
                    val isAr = _uiState.value.settings.languageCode == "ar"
                    val msg = if (isAr) {
                        "تم تصدير ملف التثبيت إلى: $savedLabel"
                    } else {
                        "Exported installer APK to: $savedLabel"
                    }
                    _uiState.update {
                        it.copy(
                            isDownloadingArtifact = false,
                            downloadedApkPath = savedLabel,
                            downloadedApkFile = apkFile,
                            userMessage = msg,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isDownloadingArtifact = false,
                            userMessage = err.message ?: "Download failed",
                        )
                    }
                },
            )
        }
    }

    fun exportConvertedAndroidProject(inspection: InspectionResult) {
        if (_uiState.value.isExportingProject) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingProject = true) }
            val result = withContext(Dispatchers.IO) {
                AndroidProjectExporter.exportConvertedProjectZip(
                    context = getApplication<Application>(),
                    result = inspection,
                )
            }
            result.fold(
                onSuccess = { bundle ->
                    val isAr = _uiState.value.settings.languageCode == "ar"
                    val msg = if (isAr) {
                        "تم تصدير مشروع أندرويد المحوّل إلى: ${bundle.downloadsLabel}"
                    } else {
                        "Exported converted Android project to: ${bundle.downloadsLabel}"
                    }
                    _uiState.update {
                        it.copy(
                            isExportingProject = false,
                            exportedProjectPath = bundle.downloadsLabel,
                            exportedProjectZipFile = bundle.zipFile,
                            userMessage = msg,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isExportingProject = false,
                            userMessage = err.message ?: "Export failed",
                        )
                    }
                },
            )
        }
    }

    private suspend fun saveApkToDownloads(sourceFile: File): String = withContext(Dispatchers.IO) {
        val context = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                return@withContext "Downloads/${sourceFile.name}"
            }
        }
        val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dest = File(fallbackDir, sourceFile.name)
        sourceFile.copyTo(dest, overwrite = true)
        dest.absolutePath
    }

    fun showUserMessage(message: String) {
        _uiState.update { it.copy(userMessage = message) }
    }

    fun consumeUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        buildPollingJob?.cancel()
    }
}
