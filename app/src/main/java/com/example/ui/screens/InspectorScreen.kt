package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.InspectionStep
import com.example.data.repository.RepoError
import com.example.domain.InspectionResult
import com.example.ui.components.VerdictBadge
import com.example.ui.theme.ForgeBannerBg
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VerdictError
import com.example.ui.viewmodel.InspectionUiState
import com.example.util.appString

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InspectorScreen(
    repoUrlInput: String,
    inspectionState: InspectionUiState,
    lastResult: InspectionResult?,
    onUrlChanged: (String) -> Unit,
    onClearUrl: () -> Unit,
    onInspectClick: () -> Unit,
    onInspectSample: (String) -> Unit,
    onOpenResult: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val isLoading = inspectionState is InspectionUiState.Loading

    val dismissEditorState: () -> Unit = {
        focusManager.clearFocus()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Hero Banner Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(ForgeBannerBg),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_forge_banner),
                    contentDescription = appString(R.string.hero_title),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x99061D14),
                                    Color(0xE605160F),
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        color = Color(0x3334D399),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, Color(0x8834D399)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Android,
                                contentDescription = null,
                                tint = Color(0xFF6EE7B7),
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = appString(R.string.hero_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFECFDF5),
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = appString(R.string.hero_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = appString(R.string.hero_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD1FAE5),
                            maxLines = 2,
                        )
                    }
                }
            }

            // Input Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OutlinedTextField(
                        value = repoUrlInput,
                        onValueChange = onUrlChanged,
                        label = { Text(appString(R.string.input_repo_label)) },
                        placeholder = {
                            Text(
                                text = appString(R.string.input_repo_hint),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        singleLine = true,
                        readOnly = isLoading,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Search,
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                dismissEditorState()
                                onInspectClick()
                            }
                        ),
                        trailingIcon = {
                            Row {
                                if (repoUrlInput.isNotEmpty() && !isLoading) {
                                    IconButton(
                                        onClick = {
                                            dismissEditorState()
                                            onClearUrl()
                                        },
                                        modifier = Modifier.testTag("clear_url_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Clear,
                                            contentDescription = appString(R.string.btn_clear),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        dismissEditorState()
                                        val clipText = clipboard.getText()?.text?.trim()
                                        if (!clipText.isNullOrEmpty()) {
                                            onUrlChanged(clipText)
                                        }
                                    },
                                    enabled = !isLoading,
                                    modifier = Modifier.testTag("paste_url_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentPaste,
                                        contentDescription = appString(R.string.btn_paste),
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repo_url_input"),
                    )

                    Button(
                        onClick = {
                            dismissEditorState()
                            onInspectClick()
                        },
                        enabled = repoUrlInput.isNotBlank() && !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("inspect_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isLoading) {
                                appString(R.string.btn_inspecting)
                            } else {
                                appString(R.string.btn_inspect)
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    // Quick Sample Chips
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = appString(R.string.quick_samples_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AssistChip(
                                onClick = {
                                    if (!isLoading) {
                                        dismissEditorState()
                                        onInspectSample("https://github.com/android/nowinandroid")
                                    }
                                },
                                label = { Text("${appString(R.string.sample_android)} (nowinandroid)") },
                                modifier = Modifier.testTag("sample_android_chip"),
                            )
                            AssistChip(
                                onClick = {
                                    if (!isLoading) {
                                        dismissEditorState()
                                        onInspectSample("https://github.com/flutter/samples")
                                    }
                                },
                                label = { Text("${appString(R.string.sample_flutter)} (samples)") },
                                modifier = Modifier.testTag("sample_flutter_chip"),
                            )
                            AssistChip(
                                onClick = {
                                    if (!isLoading) {
                                        dismissEditorState()
                                        onInspectSample("https://github.com/pallets/flask")
                                    }
                                },
                                label = { Text("${appString(R.string.sample_non_android)} (flask)") },
                                modifier = Modifier.testTag("sample_unsupported_chip"),
                            )
                        }
                    }
                }
            }

            // Loading Step Card
            AnimatedVisibility(visible = inspectionState is InspectionUiState.Loading) {
                val step = (inspectionState as? InspectionUiState.Loading)?.step
                val stepText = when (step) {
                    InspectionStep.PARSING_URL -> appString(R.string.step_parsing_url)
                    InspectionStep.FETCHING_REPO -> appString(R.string.step_fetching_repo)
                    InspectionStep.SCANNING_TREE -> appString(R.string.step_scanning_tree)
                    InspectionStep.READING_CONFIGS -> appString(R.string.step_reading_configs)
                    InspectionStep.CHECKING_RELEASES -> appString(R.string.step_checking_releases)
                    InspectionStep.ANALYZING_TOOL_WITH_AI -> appString(R.string.step_analyzing_tool_ai)
                    null -> appString(R.string.btn_inspecting)
                }
                val progress = when (step) {
                    InspectionStep.PARSING_URL -> 0.15f
                    InspectionStep.FETCHING_REPO -> 0.32f
                    InspectionStep.SCANNING_TREE -> 0.50f
                    InspectionStep.READING_CONFIGS -> 0.68f
                    InspectionStep.CHECKING_RELEASES -> 0.82f
                    InspectionStep.ANALYZING_TOOL_WITH_AI -> 0.94f
                    null -> 0.25f
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stepText,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Error Card
            AnimatedVisibility(visible = inspectionState is InspectionUiState.Error) {
                val error = (inspectionState as? InspectionUiState.Error)?.error
                val errorText = when (error) {
                    RepoError.InvalidUrl -> appString(R.string.error_invalid_url)
                    RepoError.NotFound -> appString(R.string.error_repo_not_found)
                    RepoError.RateLimited -> appString(R.string.error_rate_limit)
                    is RepoError.Network -> error.detail ?: appString(R.string.error_network)
                    null -> appString(R.string.error_network)
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = VerdictError.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, VerdictError.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = VerdictError,
                        )
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VerdictError,
                        )
                    }
                }
            }

            // Latest Inspection Quick Card
            if (lastResult != null && inspectionState !is InspectionUiState.Loading) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenResult(lastResult.fullName) }
                        .testTag("latest_result_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lastResult.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                )
                                Text(
                                    text = lastResult.description.ifBlank { lastResult.htmlUrl },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            VerdictBadge(verdict = lastResult.verdict)
                        }
                        Text(
                            text = com.example.ui.components.verdictHeadline(lastResult.verdict),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
