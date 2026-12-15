package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.UserSettings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VerdictError
import com.example.ui.theme.VerdictSuccess
import com.example.ui.viewmodel.TokenVerifyState
import com.example.util.appString

@Composable
fun SettingsScreen(
    settings: UserSettings,
    tokenVerifyState: TokenVerifyState,
    onLanguageSelected: (String) -> Unit,
    onAutoBuildToggle: (Boolean) -> Unit,
    onSaveToken: (String) -> Unit,
    onRemoveToken: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var tokenInput by remember(settings.githubToken) { mutableStateOf(settings.githubToken) }
    var showToken by remember { mutableStateOf(false) }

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
            Text(
                text = appString(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
            )

            // Language Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = appString(R.string.settings_language_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = settings.languageCode == "ar",
                            onClick = { onLanguageSelected("ar") },
                            label = { Text(appString(R.string.settings_language_ar)) },
                            modifier = Modifier.testTag("lang_ar_chip"),
                        )
                        FilterChip(
                            selected = settings.languageCode == "en",
                            onClick = { onLanguageSelected("en") },
                            label = { Text(appString(R.string.settings_language_en)) },
                            modifier = Modifier.testTag("lang_en_chip"),
                        )
                    }
                }
            }

            // Auto Build & Export Switch Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = appString(R.string.settings_auto_export_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = appString(R.string.settings_auto_export_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.autoBuildAndExportApk,
                        onCheckedChange = onAutoBuildToggle,
                        modifier = Modifier.testTag("auto_export_switch"),
                    )
                }
            }

            // GitHub Token Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = appString(R.string.settings_token_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(
                        text = appString(R.string.settings_token_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (settings.githubUsername.isNotBlank()) {
                        Surface(
                            color = VerdictSuccess.copy(alpha = 0.14f),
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
                                    text = appString(R.string.token_verified_user, settings.githubUsername),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VerdictSuccess,
                                )
                            }
                        }
                    } else if (tokenVerifyState is TokenVerifyState.Failed) {
                        Text(
                            text = appString(R.string.token_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = VerdictError,
                        )
                    }

                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text(appString(R.string.settings_token_label)) },
                        placeholder = {
                            Text(
                                text = appString(R.string.settings_token_hint),
                                fontFamily = JetBrainsMonoFontFamily,
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = null,
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_token_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveToken(tokenInput) },
                            enabled = tokenInput.isNotBlank() && tokenVerifyState !is TokenVerifyState.Verifying,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_token_button"),
                        ) {
                            if (tokenVerifyState is TokenVerifyState.Verifying) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(appString(R.string.btn_save_token))
                        }

                        if (settings.githubToken.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    tokenInput = ""
                                    onRemoveToken()
                                },
                                modifier = Modifier.testTag("remove_token_button"),
                            ) {
                                Text(appString(R.string.btn_remove_token))
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/settings/tokens/new?scopes=repo,workflow&description=Repo2APK"),
                            )
                            context.startActivity(intent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_github_token_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(appString(R.string.btn_create_github_token))
                    }
                }
            }

            // How it works Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = appString(R.string.settings_how_it_works_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(
                        text = appString(R.string.settings_how_it_works_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
