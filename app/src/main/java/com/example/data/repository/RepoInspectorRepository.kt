package com.example.data.repository

import android.content.Context
import android.util.Base64
import com.example.data.ai.AndroidToolGeneratorAi
import com.example.data.local.HistoryDao
import com.example.data.local.HistoryEntity
import com.example.data.remote.GitHubApiService
import com.example.data.remote.GitHubTreeNodeDto
import com.example.data.remote.GitHubUserDto
import com.example.data.remote.NetworkClient
import com.example.data.remote.PutFileRequestDto
import com.example.data.remote.WorkflowDispatchRequestDto
import com.example.domain.CloudBuildPhase
import com.example.domain.CloudBuildState
import com.example.domain.CompatibilityVerdict
import com.example.domain.FetchedBuildFiles
import com.example.domain.InspectionResult
import com.example.domain.ProjectAnalyzer
import com.example.domain.RepoUrlParser
import com.example.domain.WorkflowGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

sealed class RepoError(val code: String, override val message: String? = null) : Exception(message) {
    data object InvalidUrl : RepoError("invalid_url")
    data object NotFound : RepoError("not_found")
    data object RateLimited : RepoError("rate_limited")
    data class Network(val detail: String?) : RepoError("network", detail)
}

enum class InspectionStep {
    PARSING_URL,
    FETCHING_REPO,
    SCANNING_TREE,
    READING_CONFIGS,
    CHECKING_RELEASES,
    ANALYZING_TOOL_WITH_AI,
}

class RepoInspectorRepository(
    private val api: GitHubApiService = NetworkClient.gitHubApi,
    private val okHttp: OkHttpClient = NetworkClient.okHttpClient,
    private val historyDao: HistoryDao,
    appContext: Context? = null,
    private val aiToolGenerator: AndroidToolGeneratorAi = AndroidToolGeneratorAi(appContext),
) {
    private val resultAdapter = NetworkClient.moshi.adapter(InspectionResult::class.java)

    val historyFlow: Flow<List<InspectionResult>> = historyDao.observeAll().map { entities ->
        entities.mapNotNull { entity ->
            runCatching { resultAdapter.fromJson(entity.snapshotJson) }.getOrNull()
        }
    }

    suspend fun inspectRepository(
        rawUrl: String,
        token: String?,
        onStep: (InspectionStep) -> Unit,
    ): Result<InspectionResult> = withContext(Dispatchers.IO) {
        runCatching {
            onStep(InspectionStep.PARSING_URL)
            val parsed = RepoUrlParser.parse(rawUrl) ?: throw RepoError.InvalidUrl
            val auth = NetworkClient.formatAuthHeader(token)

            onStep(InspectionStep.FETCHING_REPO)
            val repoResp = try {
                api.getRepo(parsed.owner, parsed.repo, auth)
            } catch (e: IOException) {
                throw RepoError.Network(e.message)
            }

            if (repoResp.code() == 404) throw RepoError.NotFound
            if (repoResp.code() == 403 || repoResp.code() == 429) throw RepoError.RateLimited
            val repoDto = repoResp.body() ?: throw RepoError.Network("HTTP ${repoResp.code()}")

            val targetBranch = parsed.branch ?: repoDto.defaultBranch

            onStep(InspectionStep.SCANNING_TREE)
            val treeNodes: List<GitHubTreeNodeDto> = run {
                val treeResp = api.getTree(parsed.owner, parsed.repo, targetBranch, 1, auth)
                if (treeResp.isSuccessful && treeResp.body() != null) {
                    treeResp.body()!!.tree
                } else {
                    val rootResp = api.getRootContents(parsed.owner, parsed.repo, targetBranch, auth)
                    if (rootResp.isSuccessful) {
                        rootResp.body().orEmpty().map {
                            GitHubTreeNodeDto(
                                path = it.path,
                                type = if (it.type == "dir") "tree" else "blob",
                                size = it.size,
                            )
                        }
                    } else {
                        emptyList()
                    }
                }
            }

            onStep(InspectionStep.READING_CONFIGS)
            val blobPaths = treeNodes.filter { it.type == "blob" }.map { it.path }

            fun findFirst(vararg candidates: String): String? {
                for (c in candidates) {
                    val match = blobPaths.firstOrNull { it.equals(c, ignoreCase = true) }
                    if (match != null) return match
                }
                for (c in candidates) {
                    val suffixMatch = blobPaths.firstOrNull { it.endsWith("/$c", ignoreCase = true) }
                    if (suffixMatch != null) return suffixMatch
                }
                return null
            }

            val appGradlePath = findFirst(
                "app/build.gradle.kts", "app/build.gradle",
                "android/app/build.gradle.kts", "android/app/build.gradle",
            )
            val rootGradlePath = findFirst("build.gradle.kts", "build.gradle", "android/build.gradle.kts", "android/build.gradle")
            val manifestPath = findFirst("app/src/main/AndroidManifest.xml", "android/app/src/main/AndroidManifest.xml", "AndroidManifest.xml")
            val pubspecPath = findFirst("pubspec.yaml")
            val packageJsonPath = findFirst("package.json")
            val settingsPath = findFirst("settings.gradle.kts", "settings.gradle")
            val requirementsPath = findFirst("requirements.txt", "pyproject.toml")
            val readmePath = findFirst("README.md", "readme.md", "README.rst", "README.txt")
            val representativeCodePaths = selectRepresentativeSourcePaths(blobPaths)

            val fetchedFiles = coroutineScope {
                val appG = async { appGradlePath?.let { fetchDecodedFile(parsed.owner, parsed.repo, it, targetBranch, auth) } }
                val rootG = async { rootGradlePath?.let { fetchDecodedFile(parsed.owner, parsed.repo, it, targetBranch, auth) } }
                val man = async { manifestPath?.let { fetchDecodedFile(parsed.owner, parsed.repo, it, targetBranch, auth) } }
                val pub = async { pubspecPath?.let { fetchDecodedFile(parsed.owner, parsed.repo, it, targetBranch, auth) } }
                val pkg = async { packageJsonPath?.let { fetchDecodedFile(parsed.owner, parsed.repo, it, targetBranch, auth) } }
                val setG = async { settingsPath?.let { fetchDecodedFile(parsed.owner, parsed.repo, it, targetBranch, auth) } }
                val reqs = async { requirementsPath?.let { fetchDecodedFile(parsed.owner, parsed.repo, it, targetBranch, auth) } }
                val readme = async { readmePath?.let { fetchDecodedFile(parsed.owner, parsed.repo, it, targetBranch, auth) } }
                val codeSamples = representativeCodePaths.map { codePath ->
                    codePath to async { fetchDecodedFile(parsed.owner, parsed.repo, codePath, targetBranch, auth) }
                }

                val readmeText = readme.await()
                val reqsText = reqs.await()
                val pkgText = pkg.await()
                val sourceSnippet = buildSourceContextSnippet(
                    blobPaths = blobPaths,
                    readme = readmeText,
                    packageJson = pkgText,
                    requirements = reqsText,
                    codeFiles = codeSamples.mapNotNull { (p, deferred) ->
                        deferred.await()?.let { content -> p to content }
                    },
                )

                FetchedBuildFiles(
                    appGradleContent = appG.await(),
                    rootGradleContent = rootG.await(),
                    manifestContent = man.await(),
                    pubspecContent = pub.await(),
                    packageJsonContent = pkgText,
                    settingsGradleContent = setG.await(),
                    requirementsContent = reqsText,
                    readmeContent = readmeText,
                    sourceContextSnippet = sourceSnippet,
                    inspectedCodeFiles = representativeCodePaths,
                )
            }

            onStep(InspectionStep.CHECKING_RELEASES)
            val releases = runCatching {
                val relResp = api.getReleases(parsed.owner, parsed.repo, 10, auth)
                if (relResp.isSuccessful) relResp.body().orEmpty() else emptyList()
            }.getOrDefault(emptyList())

            var result = ProjectAnalyzer.analyze(
                repo = repoDto,
                branch = targetBranch,
                treeNodes = treeNodes,
                files = fetchedFiles,
                releases = releases,
            )

            if (result.verdict == CompatibilityVerdict.AI_REBUILD_ANDROID) {
                onStep(InspectionStep.ANALYZING_TOOL_WITH_AI)
                result = enrichWithAiToolBuild(result)
            }

            saveToHistory(result)
            result
        }
    }

    suspend fun retryAiToolGeneration(inspection: InspectionResult): InspectionResult = withContext(Dispatchers.IO) {
        val updated = enrichWithAiToolBuild(inspection)
        saveToHistory(updated)
        updated
    }

    private suspend fun enrichWithAiToolBuild(inspection: InspectionResult): InspectionResult {
        val contextSnippet = inspection.sourceContextSnippet
            ?: "Repository: ${inspection.fullName}\nFiles: ${inspection.detectedFiles.joinToString(", ")}"

        val generatedResult = aiToolGenerator.generateNativeAndroidTool(
            fullName = inspection.fullName,
            repoName = inspection.repo,
            description = inspection.description,
            primaryLanguage = inspection.primaryLanguage,
            sourceContextSnippet = contextSnippet,
        )

        return generatedResult.fold(
            onSuccess = { generated ->
                val workflow = WorkflowGenerator.generateAiRebuiltWorkflow(
                    repoName = inspection.repo,
                    appTitle = generated.androidAppTitle,
                    mainActivityKt = generated.mainActivityKt,
                    usesInternet = generated.usesInternetPermission,
                )
                inspection.copy(
                    toolHowItWorks = generated.toolHowItWorks,
                    generatedAppTitle = generated.androidAppTitle,
                    adaptationSteps = generated.implementedFeatures,
                    generatedKotlinCode = generated.mainActivityKt,
                    generatedUsesInternet = generated.usesInternetPermission,
                    generatedWorkflowYaml = workflow,
                    aiGenerationError = null,
                )
            },
            onFailure = { err ->
                inspection.copy(
                    aiGenerationError = err.message ?: "Failed to analyze tool and generate Android code.",
                    generatedWorkflowYaml = null,
                )
            },
        )
    }

    private fun selectRepresentativeSourcePaths(blobPaths: List<String>): List<String> {
        val ignoredDirs = listOf("node_modules/", "dist/", "build/", ".git/", "venv/", "__pycache__/", "test/", "tests/")
        val codeExts = listOf(
            ".py", ".js", ".ts", ".jsx", ".tsx", ".mjs", ".cjs",
            ".dart", ".vue", ".svelte", ".html",
            ".go", ".rs", ".swift", ".rb", ".php",
            ".java", ".kt", ".cs", ".c", ".cpp", ".sh"
        )
        val priorityNames = listOf(
            "main.py", "app.py", "cli.py",
            "index.js", "index.ts", "index.mjs", "server.js", "app.js",
            "lib/main.dart", "main.dart", "app.tsx", "app.jsx", "app.vue", "index.html",
            "main.go", "src/main.rs", "src/lib.rs", "Package.swift",
            "MainActivity.kt", "MainActivity.java"
        )

        val eligible = blobPaths.filter { path ->
            val lower = path.lowercase()
            ignoredDirs.none { lower.contains(it) } && codeExts.any { lower.endsWith(it) }
        }

        val prioritized = eligible.sortedBy { path ->
            val name = path.substringAfterLast('/').lowercase()
            when {
                priorityNames.any { path.equals(it, ignoreCase = true) || name == it } -> 0
                !path.contains('/') -> 1
                else -> 2
            }
        }
        return prioritized.take(3)
    }

    private fun buildSourceContextSnippet(
        blobPaths: List<String>,
        readme: String?,
        packageJson: String?,
        requirements: String?,
        codeFiles: List<Pair<String, String>>,
    ): String = buildString {
        appendLine("File Tree (first 60 files):")
        blobPaths.take(60).forEach { appendLine("- $it") }
        if (!readme.isNullOrBlank()) {
            appendLine("\n--- README ---")
            appendLine(readme.take(4500))
        }
        if (!packageJson.isNullOrBlank()) {
            appendLine("\n--- package.json ---")
            appendLine(packageJson.take(1500))
        }
        if (!requirements.isNullOrBlank()) {
            appendLine("\n--- requirements / dependencies ---")
            appendLine(requirements.take(1000))
        }
        codeFiles.forEach { (path, content) ->
            appendLine("\n--- SOURCE: $path ---")
            appendLine(content.take(2500))
        }
    }

    private suspend fun fetchDecodedFile(
        owner: String,
        repo: String,
        path: String,
        branch: String,
        auth: String?,
    ): String? = runCatching {
        val resp = api.getFileContent(owner, repo, path, branch, auth)
        if (!resp.isSuccessful) return@runCatching null
        val dto = resp.body() ?: return@runCatching null
        val rawContent = dto.content ?: return@runCatching null
        val cleaned = rawContent.replace("\n", "").replace("\r", "")
        String(Base64.decode(cleaned, Base64.DEFAULT), Charsets.UTF_8)
    }.getOrNull()

    private suspend fun saveToHistory(result: InspectionResult) {
        val json = resultAdapter.toJson(result)
        historyDao.upsert(
            HistoryEntity(
                fullName = result.fullName,
                owner = result.owner,
                repo = result.repo,
                htmlUrl = result.htmlUrl,
                description = result.description,
                avatarUrl = result.avatarUrl,
                verdictName = result.verdict.name,
                stackName = result.stack.name,
                canConvert = result.canConvert,
                stars = result.stars,
                primaryLanguage = result.primaryLanguage,
                releaseApkCount = result.releaseApks.size,
                snapshotJson = json,
                inspectedAtMillis = result.inspectedAtMillis,
            )
        )
    }

    suspend fun deleteHistoryItem(fullName: String) {
        historyDao.deleteByFullName(fullName)
    }

    suspend fun clearHistory() {
        historyDao.clearAll()
    }

    suspend fun verifyToken(token: String): Result<GitHubUserDto> = withContext(Dispatchers.IO) {
        runCatching {
            val auth = NetworkClient.formatAuthHeader(token) ?: throw IllegalArgumentException("Empty token")
            val resp = api.getAuthenticatedUser(auth)
            if (!resp.isSuccessful || resp.body() == null) {
                throw IllegalStateException("GitHub rejected token (${resp.code()})")
            }
            resp.body()!!
        }
    }

    suspend fun startCloudBuild(
        inspection: InspectionResult,
        token: String,
        currentUsername: String,
        onStateChange: (CloudBuildState) -> Unit,
    ): CloudBuildState = withContext(Dispatchers.IO) {
        val auth = NetworkClient.formatAuthHeader(token)
            ?: return@withContext CloudBuildState(
                phase = CloudBuildPhase.ERROR,
                errorMessage = "GitHub token is missing",
            )

        val workflowYaml = inspection.generatedWorkflowYaml
            ?: return@withContext CloudBuildState(
                phase = CloudBuildPhase.ERROR,
                errorMessage = "Repository cannot be built into an APK",
            )

        try {
            var targetOwner = inspection.owner
            var targetRepo = inspection.repo
            var targetBranch = inspection.defaultBranch

            // Fork if the user does not own the repo
            if (!inspection.owner.equals(currentUsername, ignoreCase = true)) {
                onStateChange(CloudBuildState(phase = CloudBuildPhase.FORKING))
                val forkResp = api.forkRepo(inspection.owner, inspection.repo, auth)
                if (!forkResp.isSuccessful || forkResp.body() == null) {
                    return@withContext CloudBuildState(
                        phase = CloudBuildPhase.ERROR,
                        errorMessage = "Fork failed (${forkResp.code()}): ${forkResp.message()}",
                    )
                }
                val forked = forkResp.body()!!
                targetOwner = forked.owner.login
                targetRepo = forked.name
                targetBranch = forked.defaultBranch
                // Wait briefly for GitHub to finish initializing the fork
                delay(3500)
            }

            onStateChange(
                CloudBuildState(
                    phase = CloudBuildPhase.CONFIGURING_WORKFLOW,
                    targetOwner = targetOwner,
                    targetRepo = targetRepo,
                )
            )

            val workflowPath = ".github/workflows/repo2apk-build.yml"
            val existingFileResp = api.getFileContent(targetOwner, targetRepo, workflowPath, targetBranch, auth)
            val existingSha = if (existingFileResp.isSuccessful) existingFileResp.body()?.sha else null

            val encodedYaml = Base64.encodeToString(workflowYaml.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val putResp = api.putFile(
                owner = targetOwner,
                repo = targetRepo,
                path = workflowPath,
                body = PutFileRequestDto(
                    message = "Configure Repo2APK GitHub Actions APK build workflow",
                    content = encodedYaml,
                    branch = targetBranch,
                    sha = existingSha,
                ),
                authHeader = auth,
            )
            if (!putResp.isSuccessful) {
                return@withContext CloudBuildState(
                    phase = CloudBuildPhase.ERROR,
                    targetOwner = targetOwner,
                    targetRepo = targetRepo,
                    errorMessage = "Failed to add workflow (${putResp.code()}). Ensure token has 'workflow' & 'repo' scopes.",
                )
            }

            onStateChange(
                CloudBuildState(
                    phase = CloudBuildPhase.TRIGGERING,
                    targetOwner = targetOwner,
                    targetRepo = targetRepo,
                )
            )

            delay(1500)
            val workflowsResp = api.getWorkflows(targetOwner, targetRepo, auth)
            val targetWorkflow = workflowsResp.body()?.workflows?.firstOrNull {
                it.path.endsWith("repo2apk-build.yml")
            }

            if (targetWorkflow != null) {
                api.dispatchWorkflow(
                    owner = targetOwner,
                    repo = targetRepo,
                    workflowId = targetWorkflow.id,
                    body = WorkflowDispatchRequestDto(ref = targetBranch),
                    authHeader = auth,
                )
            }

            delay(2500)
            val state = fetchLatestRunState(targetOwner, targetRepo, auth)
            onStateChange(state)
            state
        } catch (e: Exception) {
            val err = CloudBuildState(
                phase = CloudBuildPhase.ERROR,
                errorMessage = e.message ?: "Unexpected cloud build error",
            )
            onStateChange(err)
            err
        }
    }

    suspend fun fetchLatestRunState(
        owner: String,
        repo: String,
        authHeader: String,
    ): CloudBuildState = withContext(Dispatchers.IO) {
        val runsResp = api.getWorkflowRuns(owner, repo, 5, authHeader)
        val run = runsResp.body()?.workflowRuns?.firstOrNull()
            ?: return@withContext CloudBuildState(
                phase = CloudBuildPhase.QUEUED,
                targetOwner = owner,
                targetRepo = repo,
            )

        when (run.status) {
            "completed" -> {
                if (run.conclusion == "success") {
                    val artifactsResp = api.getRunArtifacts(owner, repo, run.id, authHeader)
                    val artifact = artifactsResp.body()?.artifacts?.firstOrNull { !it.expired }
                    CloudBuildState(
                        phase = CloudBuildPhase.COMPLETED_SUCCESS,
                        targetOwner = owner,
                        targetRepo = repo,
                        runId = run.id,
                        runHtmlUrl = run.htmlUrl,
                        artifactName = artifact?.name,
                        artifactDownloadUrl = artifact?.archiveDownloadUrl,
                        artifactSizeBytes = artifact?.sizeInBytes ?: 0L,
                    )
                } else {
                    CloudBuildState(
                        phase = CloudBuildPhase.COMPLETED_FAILURE,
                        targetOwner = owner,
                        targetRepo = repo,
                        runId = run.id,
                        runHtmlUrl = run.htmlUrl,
                    )
                }
            }

            "in_progress" -> CloudBuildState(
                phase = CloudBuildPhase.IN_PROGRESS,
                targetOwner = owner,
                targetRepo = repo,
                runId = run.id,
                runHtmlUrl = run.htmlUrl,
            )

            else -> CloudBuildState(
                phase = CloudBuildPhase.QUEUED,
                targetOwner = owner,
                targetRepo = repo,
                runId = run.id,
                runHtmlUrl = run.htmlUrl,
            )
        }
    }

    suspend fun downloadAndExtractApkFromArtifact(
        artifactUrl: String,
        token: String,
        outputDir: File,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val auth = NetworkClient.formatAuthHeader(token) ?: throw IllegalStateException("Missing token")
            val request = Request.Builder()
                .url(artifactUrl)
                .header("Authorization", auth)
                .build()
            val response = okHttp.newCall(request).execute()
            if (!response.isSuccessful) {
                throw IOException("Artifact download failed: HTTP ${response.code}")
            }
            val zipBytes = response.body?.bytes() ?: throw IOException("Empty artifact response")
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                        val safeFileName = File(entry.name).name
                        val outFile = File(outputDir, safeFileName)
                        outFile.outputStream().use { fos ->
                            zis.copyTo(fos)
                        }
                        return@runCatching outFile
                    }
                    entry = zis.nextEntry
                }
            }
            throw IOException("No .apk file found inside artifact archive")
        }
    }
}
