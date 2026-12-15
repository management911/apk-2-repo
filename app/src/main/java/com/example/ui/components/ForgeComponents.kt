package com.example.ui.components

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.CloudBuildPhase
import com.example.domain.CloudBuildState
import com.example.domain.CompatibilityVerdict
import com.example.domain.DetectedAndroidSpecs
import com.example.domain.InspectionResult
import com.example.domain.ProjectStack
import com.example.domain.ReleaseApkAsset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VerdictError
import com.example.ui.theme.VerdictSuccess
import com.example.ui.theme.VerdictWarning
import com.example.util.appString

@Composable
fun VerdictBadge(verdict: CompatibilityVerdict, modifier: Modifier = Modifier) {
    val aiColor = Color(0xFF0284C7)
    val (bgColor, contentColor, icon, label) = when (verdict) {
        CompatibilityVerdict.CONVERTIBLE_NATIVE,
        CompatibilityVerdict.CONVERTIBLE_CROSS_PLATFORM -> Quad(
            VerdictSuccess.copy(alpha = 0.16f),
            VerdictSuccess,
            Icons.Filled.CheckCircle,
            appString(R.string.verdict_yes_badge),
        )
        CompatibilityVerdict.CONVERTIBLE_WITH_MODS -> Quad(
            VerdictWarning.copy(alpha = 0.18f),
            VerdictWarning,
            Icons.Filled.Warning,
            appString(R.string.verdict_mods_badge),
        )
        CompatibilityVerdict.AI_REBUILD_ANDROID -> Quad(
            aiColor.copy(alpha = 0.16f),
            aiColor,
            Icons.Filled.RocketLaunch,
            appString(R.string.verdict_ai_badge),
        )
        CompatibilityVerdict.NOT_CONVERTIBLE -> Quad(
            VerdictError.copy(alpha = 0.16f),
            VerdictError,
            Icons.Filled.Cancel,
            appString(R.string.verdict_no_badge),
        )
    }

    Surface(
        modifier = modifier,
        color = bgColor,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun stackDisplayName(stack: ProjectStack): String {
    return when (stack) {
        ProjectStack.NATIVE_ANDROID -> appString(R.string.stack_native_android)
        ProjectStack.FLUTTER -> appString(R.string.stack_flutter)
        ProjectStack.REACT_NATIVE -> appString(R.string.stack_react_native)
        ProjectStack.CAPACITOR_CORDOVA -> appString(R.string.stack_capacitor)
        ProjectStack.WEB_APP -> appString(R.string.stack_web_app)
        ProjectStack.PYTHON_MOBILE -> appString(R.string.stack_python_mobile)
        ProjectStack.IOS_ONLY -> appString(R.string.stack_ios_only)
        ProjectStack.ANDROID_LIBRARY_ONLY -> appString(R.string.stack_library_only)
        ProjectStack.BACKEND_OR_CLI -> appString(R.string.stack_backend_cli)
        ProjectStack.DOCS_OR_EMPTY -> appString(R.string.stack_docs_empty)
        ProjectStack.UNSUPPORTED -> appString(R.string.stack_unsupported)
    }
}

@Composable
fun verdictHeadline(verdict: CompatibilityVerdict): String {
    return when (verdict) {
        CompatibilityVerdict.CONVERTIBLE_NATIVE -> appString(R.string.verdict_convertible_native)
        CompatibilityVerdict.CONVERTIBLE_CROSS_PLATFORM -> appString(R.string.verdict_convertible_cross)
        CompatibilityVerdict.CONVERTIBLE_WITH_MODS -> appString(R.string.verdict_convertible_mods)
        CompatibilityVerdict.AI_REBUILD_ANDROID -> appString(R.string.verdict_ai_rebuild)
        CompatibilityVerdict.NOT_CONVERTIBLE -> appString(R.string.verdict_not_convertible)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepoVerdictSummaryCard(
    result: InspectionResult,
    isArabic: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val accent = when (result.verdict) {
        CompatibilityVerdict.CONVERTIBLE_NATIVE,
        CompatibilityVerdict.CONVERTIBLE_CROSS_PLATFORM -> VerdictSuccess
        CompatibilityVerdict.CONVERTIBLE_WITH_MODS -> VerdictWarning
        CompatibilityVerdict.AI_REBUILD_ANDROID -> Color(0xFF0284C7)
        CompatibilityVerdict.NOT_CONVERTIBLE -> VerdictError
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!result.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = result.avatarUrl,
                        contentDescription = result.owner,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Android,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (result.description.isNotBlank()) {
                        Text(
                            text = result.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                VerdictBadge(verdict = result.verdict)
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                color = accent.copy(alpha = 0.10f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = verdictHeadline(result.verdict),
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = {},
                    label = { Text(stackDisplayName(result.stack)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                )
                AssistChip(
                    onClick = {},
                    label = { Text(appString(R.string.label_stars, result.stars)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                )
                AssistChip(
                    onClick = {},
                    label = { Text(appString(R.string.label_default_branch, result.defaultBranch)) },
                )
                AssistChip(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(result.htmlUrl))
                        context.startActivity(intent)
                    },
                    label = { Text("GitHub") },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = appString(R.string.section_analysis_reasons),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(8.dp))

            result.reasons.forEach { reason ->
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .size(16.dp),
                    )
                    Text(
                        text = reason.get(isArabic),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
fun AndroidSpecsCard(specs: DetectedAndroidSpecs, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = appString(R.string.section_android_specs),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            SpecRow(
                label = appString(R.string.label_application_id),
                value = specs.applicationId ?: appString(R.string.label_unknown),
                isMono = true,
            )
            SpecRow(
                label = appString(R.string.label_build_system),
                value = specs.buildSystem,
            )
            SpecRow(
                label = appString(R.string.label_min_sdk),
                value = specs.minSdk ?: appString(R.string.label_unknown),
            )
            SpecRow(
                label = appString(R.string.label_target_sdk),
                value = specs.targetSdk ?: appString(R.string.label_unknown),
            )
            SpecRow(
                label = appString(R.string.label_compile_sdk),
                value = specs.compileSdk ?: appString(R.string.label_unknown),
            )
            SpecRow(
                label = appString(R.string.label_gradle_wrapper),
                value = if (specs.hasGradleWrapper) {
                    appString(R.string.label_present)
                } else {
                    appString(R.string.label_missing)
                },
            )
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String, isMono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = if (isMono) JetBrainsMonoFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ReleaseApksCard(
    apks: List<ReleaseApkAsset>,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = appString(R.string.section_release_apks),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            if (apks.isEmpty()) {
                Text(
                    text = appString(R.string.no_release_apks),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                apks.forEach { asset ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Android,
                                    contentDescription = null,
                                    tint = VerdictSuccess,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = asset.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${asset.tagName} • ${formatBytes(asset.sizeBytes)} • ${asset.downloadCount} downloads",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        enqueueApkDownload(context, asset, onFeedback)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("download_release_apk_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(appString(R.string.btn_download_apk))
                                }
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(asset.releaseHtmlUrl))
                                        context.startActivity(intent)
                                    },
                                ) {
                                    Text(appString(R.string.btn_open_release))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun enqueueApkDownload(
    context: Context,
    asset: ReleaseApkAsset,
    onFeedback: (String) -> Unit,
) {
    try {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(asset.downloadUrl))
            .setTitle(asset.name)
            .setDescription("Repo2APK (${asset.tagName})")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, asset.name)
            .setMimeType("application/vnd.android.package-archive")
        dm.enqueue(request)
        onFeedback(context.getString(R.string.download_started, asset.name))
    } catch (e: Exception) {
        onFeedback(context.getString(R.string.download_failed, e.message ?: ""))
    }
}

@Composable
fun CloudBuildCard(
    hasToken: Boolean,
    username: String,
    cloudBuildState: CloudBuildState,
    isDownloadingArtifact: Boolean,
    isExportingProject: Boolean,
    downloadedApkPath: String?,
    downloadedApkFile: java.io.File?,
    exportedProjectPath: String?,
    exportedProjectZipFile: java.io.File?,
    onGoToSettings: () -> Unit,
    onStartBuild: () -> Unit,
    onRefreshStatus: () -> Unit,
    onDownloadArtifact: () -> Unit,
    onShareBuiltApk: (java.io.File) -> Unit,
    onExportProjectZip: () -> Unit,
    onShareProjectZip: (java.io.File) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = appString(R.string.section_cloud_build),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (!hasToken) {
                Text(
                    text = appString(R.string.cloud_build_desc_no_token),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/settings/tokens/new?scopes=repo,workflow&description=Repo2APK"),
                        )
                        context.startActivity(intent)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_github_token_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(appString(R.string.btn_create_github_token))
                }
                OutlinedButton(
                    onClick = onGoToSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("go_to_settings_button"),
                ) {
                    Text(appString(R.string.btn_go_to_settings))
                }
            } else {
                Text(
                    text = appString(R.string.cloud_build_desc_ready, username.ifBlank { "GitHub" }),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val isBusy = cloudBuildState.phase in setOf(
                    CloudBuildPhase.FORKING,
                    CloudBuildPhase.CONFIGURING_WORKFLOW,
                    CloudBuildPhase.TRIGGERING,
                    CloudBuildPhase.QUEUED,
                    CloudBuildPhase.IN_PROGRESS,
                )

                if (cloudBuildState.phase != CloudBuildPhase.IDLE) {
                    val statusLabel = when (cloudBuildState.phase) {
                        CloudBuildPhase.FORKING -> appString(R.string.build_status_forking)
                        CloudBuildPhase.CONFIGURING_WORKFLOW -> appString(R.string.build_status_configuring)
                        CloudBuildPhase.TRIGGERING -> appString(R.string.build_status_triggering)
                        CloudBuildPhase.QUEUED -> appString(R.string.build_status_queued)
                        CloudBuildPhase.IN_PROGRESS -> appString(R.string.build_status_in_progress)
                        CloudBuildPhase.COMPLETED_SUCCESS -> appString(R.string.build_status_success)
                        CloudBuildPhase.COMPLETED_FAILURE -> appString(R.string.build_status_failure)
                        CloudBuildPhase.ERROR -> cloudBuildState.errorMessage ?: "Error"
                        CloudBuildPhase.IDLE -> appString(R.string.build_status_idle)
                    }

                    val statusColor = when (cloudBuildState.phase) {
                        CloudBuildPhase.COMPLETED_SUCCESS -> VerdictSuccess
                        CloudBuildPhase.COMPLETED_FAILURE, CloudBuildPhase.ERROR -> VerdictError
                        else -> MaterialTheme.colorScheme.primary
                    }

                    Surface(
                        color = statusColor.copy(alpha = 0.12f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = statusColor,
                                )
                            } else {
                                Icon(
                                    imageVector = if (cloudBuildState.phase == CloudBuildPhase.COMPLETED_SUCCESS) {
                                        Icons.Filled.CheckCircle
                                    } else {
                                        Icons.Filled.Warning
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                )
                            }
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = statusColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onStartBuild,
                        enabled = !isBusy && !isDownloadingArtifact,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_cloud_build_button"),
                    ) {
                        Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(appString(R.string.btn_start_cloud_build))
                    }

                    if (cloudBuildState.targetOwner != null) {
                        OutlinedButton(
                            onClick = onRefreshStatus,
                            modifier = Modifier.testTag("refresh_build_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = appString(R.string.btn_check_build_status))
                        }
                    }
                }

                if (cloudBuildState.artifactDownloadUrl != null && downloadedApkFile == null) {
                    Button(
                        onClick = onDownloadArtifact,
                        enabled = !isDownloadingArtifact,
                        colors = ButtonDefaults.buttonColors(containerColor = VerdictSuccess, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_artifact_button"),
                    ) {
                        if (isDownloadingArtifact) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Filled.Download, contentDescription = null)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "${appString(R.string.btn_download_artifact)} (${formatBytes(cloudBuildState.artifactSizeBytes)})"
                        )
                    }
                }

                if (!downloadedApkPath.isNullOrBlank()) {
                    Surface(
                        color = VerdictSuccess.copy(alpha = 0.12f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = VerdictSuccess)
                            Text(
                                text = appString(R.string.exported_apk_success, downloadedApkPath),
                                style = MaterialTheme.typography.bodySmall,
                                color = VerdictSuccess,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (downloadedApkFile != null && downloadedApkFile.exists()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onShareBuiltApk(downloadedApkFile) },
                            colors = ButtonDefaults.buttonColors(containerColor = VerdictSuccess, contentColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_built_apk_button"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(appString(R.string.btn_share_built_apk))
                        }
                        OutlinedButton(
                            onClick = { com.example.util.AppShareHelper.openDownloadsFolder(context) },
                        ) {
                            Text(appString(R.string.btn_open_downloads))
                        }
                    }
                }

                if (!cloudBuildState.runHtmlUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cloudBuildState.runHtmlUrl)))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(appString(R.string.btn_open_workflow_run))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            OutlinedButton(
                onClick = onExportProjectZip,
                enabled = !isExportingProject,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_project_zip_button"),
            ) {
                if (isExportingProject) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(appString(R.string.exporting_project_zip))
                } else {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(appString(R.string.btn_export_project_zip))
                }
            }

            if (!exportedProjectPath.isNullOrBlank() && exportedProjectZipFile != null && exportedProjectZipFile.exists()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = exportedProjectPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = VerdictSuccess,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    OutlinedButton(
                        onClick = { onShareProjectZip(exportedProjectZipFile) },
                        modifier = Modifier.testTag("share_project_zip_button"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(appString(R.string.btn_share_project_zip))
                    }
                }
            }
        }
    }
}

@Composable
fun WorkflowYamlCard(
    yaml: String,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val copiedMsg = appString(R.string.copied_to_clipboard)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = appString(R.string.section_workflow_yaml),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Surface(
                color = Color(0xFF0C1411),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = yaml,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFA7F3D0),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(yaml))
                        onCopied(copiedMsg)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("copy_yaml_button"),
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(appString(R.string.btn_copy_yaml))
                }
                OutlinedButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "repo2apk-build.yml")
                            putExtra(Intent.EXTRA_TEXT, yaml)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, null))
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(appString(R.string.btn_share_yaml))
                }
            }
        }
    }
}

@Composable
fun AdaptationStepsCard(
    steps: List<com.example.domain.BilingualText>,
    isArabic: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, VerdictWarning.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.Code, contentDescription = null, tint = VerdictWarning)
                Text(
                    text = appString(R.string.section_code_modifications),
                    style = MaterialTheme.typography.titleMedium,
                    color = VerdictWarning,
                )
            }
            steps.forEachIndexed { index, step ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = "${index + 1}.",
                        style = MaterialTheme.typography.titleSmall,
                        color = VerdictWarning,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = step.get(isArabic),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
fun ToolHowItWorksCard(
    appTitle: String?,
    howItWorks: com.example.domain.BilingualText,
    isArabic: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = Color(0xFF0284C7)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.RocketLaunch, contentDescription = null, tint = accent)
                Text(
                    text = appString(R.string.section_tool_how_it_works),
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                )
            }
            if (!appTitle.isNullOrBlank()) {
                AssistChip(
                    onClick = {},
                    label = { Text(appTitle) },
                    leadingIcon = {
                        Icon(Icons.Filled.Android, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                )
            }
            Text(
                text = howItWorks.get(isArabic),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun GeneratedAndroidSourceCard(
    kotlinCode: String,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val copiedMsg = appString(R.string.copied_to_clipboard)
    val accent = Color(0xFF0284C7)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.Android, contentDescription = null, tint = accent)
                Text(
                    text = appString(R.string.section_generated_kotlin),
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                )
            }

            Surface(
                color = Color(0xFF0C1411),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = kotlinCode,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFBAE6FD),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp),
                )
            }

            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(kotlinCode))
                    onCopied(copiedMsg)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("copy_generated_kotlin_button"),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(appString(R.string.btn_copy_kotlin))
            }
        }
    }
}

@Composable
fun AiGenerationErrorCard(
    errorMessage: String,
    isRetrying: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = VerdictError.copy(alpha = 0.10f)),
        border = BorderStroke(1.dp, VerdictError.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = appString(R.string.ai_error_prefix, errorMessage),
                style = MaterialTheme.typography.bodyMedium,
                color = VerdictError,
            )
            Button(
                onClick = onRetry,
                enabled = !isRetrying,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("retry_ai_build_button"),
            ) {
                if (isRetrying) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(appString(R.string.ai_retrying))
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(appString(R.string.btn_retry_ai_build))
                }
            }
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) String.format("%.1f MB", mb) else String.format("%.0f KB", kb)
}
