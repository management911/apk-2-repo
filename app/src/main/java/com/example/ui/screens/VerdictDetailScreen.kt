package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CloudBuildState
import com.example.domain.InspectionResult
import com.example.ui.components.AdaptationStepsCard
import com.example.ui.components.AiGenerationErrorCard
import com.example.ui.components.AndroidSpecsCard
import com.example.ui.components.CloudBuildCard
import com.example.ui.components.GeneratedAndroidSourceCard
import com.example.ui.components.ReleaseApksCard
import com.example.ui.components.RepoVerdictSummaryCard
import com.example.ui.components.ToolHowItWorksCard
import com.example.ui.components.WorkflowYamlCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.appString

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VerdictDetailScreen(
    result: InspectionResult,
    isArabic: Boolean,
    hasGitHubToken: Boolean,
    githubUsername: String,
    cloudBuildState: CloudBuildState,
    isDownloadingArtifact: Boolean,
    isRetryingAi: Boolean,
    isExportingProject: Boolean,
    downloadedApkPath: String?,
    downloadedApkFile: java.io.File?,
    exportedProjectPath: String?,
    exportedProjectZipFile: java.io.File?,
    onBack: () -> Unit,
    onGoToSettings: () -> Unit,
    onStartCloudBuild: () -> Unit,
    onRefreshBuildStatus: () -> Unit,
    onDownloadArtifact: () -> Unit,
    onShareBuiltApk: (java.io.File) -> Unit,
    onExportProjectZip: () -> Unit,
    onShareProjectZip: (java.io.File) -> Unit,
    onRetryAi: () -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = result.fullName,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = appString(R.string.btn_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                RepoVerdictSummaryCard(
                    result = result,
                    isArabic = isArabic,
                )

                result.toolHowItWorks?.let { howItWorks ->
                    ToolHowItWorksCard(
                        appTitle = result.generatedAppTitle,
                        howItWorks = howItWorks,
                        isArabic = isArabic,
                    )
                }

                if (!result.aiGenerationError.isNullOrBlank()) {
                    AiGenerationErrorCard(
                        errorMessage = result.aiGenerationError,
                        isRetrying = isRetryingAi,
                        onRetry = onRetryAi,
                    )
                }

                if (result.canConvert && result.generatedWorkflowYaml != null) {
                    CloudBuildCard(
                        hasToken = hasGitHubToken,
                        username = githubUsername,
                        cloudBuildState = cloudBuildState,
                        isDownloadingArtifact = isDownloadingArtifact,
                        isExportingProject = isExportingProject,
                        downloadedApkPath = downloadedApkPath,
                        downloadedApkFile = downloadedApkFile,
                        exportedProjectPath = exportedProjectPath,
                        exportedProjectZipFile = exportedProjectZipFile,
                        onGoToSettings = onGoToSettings,
                        onStartBuild = onStartCloudBuild,
                        onRefreshStatus = onRefreshBuildStatus,
                        onDownloadArtifact = onDownloadArtifact,
                        onShareBuiltApk = onShareBuiltApk,
                        onExportProjectZip = onExportProjectZip,
                        onShareProjectZip = onShareProjectZip,
                    )
                }

                if (result.canConvert || result.releaseApks.isNotEmpty()) {
                    ReleaseApksCard(
                        apks = result.releaseApks,
                        onFeedback = onFeedback,
                    )
                }

                if (result.adaptationSteps.isNotEmpty()) {
                    AdaptationStepsCard(
                        steps = result.adaptationSteps,
                        isArabic = isArabic,
                    )
                }

                result.androidSpecs?.let { specs ->
                    AndroidSpecsCard(specs = specs)
                }

                if (result.detectedFiles.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = appString(R.string.section_detected_files),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                result.detectedFiles.forEach { filePath ->
                                    AssistChip(
                                        onClick = {},
                                        label = {
                                            Text(
                                                text = filePath,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                if (result.canConvert && result.generatedWorkflowYaml != null) {
                    result.generatedKotlinCode?.let { ktCode ->
                        GeneratedAndroidSourceCard(
                            kotlinCode = ktCode,
                            onCopied = onFeedback,
                        )
                    }

                    WorkflowYamlCard(
                        yaml = result.generatedWorkflowYaml,
                        onCopied = onFeedback,
                    )
                }
            }
        }
    }
}
