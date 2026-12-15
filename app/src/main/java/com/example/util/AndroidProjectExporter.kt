package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.R
import com.example.domain.InspectionResult
import com.example.domain.WorkflowGenerator
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportedBundleResult(
    val zipFile: File,
    val downloadsLabel: String,
)

object AndroidProjectExporter {

    fun exportConvertedProjectZip(
        context: Context,
        result: InspectionResult,
    ): Result<ExportedBundleResult> = runCatching {
        val safeName = result.repo
            .replace(Regex("[^A-Za-z0-9._-]"), "-")
            .lowercase()
            .ifBlank { "repo2apk" }
        val fileName = "$safeName-android-project.zip"

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val zipFile = File(exportDir, fileName)

        val filesMap = linkedMapOf<String, String>()

        if (!result.generatedKotlinCode.isNullOrBlank()) {
            val androidFiles = WorkflowGenerator.generateAiAndroidProjectFiles(
                repoName = result.repo,
                appTitle = result.generatedAppTitle ?: result.repo,
                mainActivityKt = result.generatedKotlinCode,
                usesInternet = result.generatedUsesInternet,
            )
            filesMap.putAll(androidFiles)
        }

        result.generatedWorkflowYaml?.takeIf { it.isNotBlank() }?.let { yaml ->
            filesMap[".github/workflows/repo2apk-build.yml"] = yaml
        }

        filesMap["REPO2APK_SUMMARY.md"] = buildString {
            appendLine("# ${result.fullName} -> Android")
            appendLine()
            appendLine("- Repository: ${result.htmlUrl}")
            appendLine("- Stack: ${result.stack.name}")
            appendLine("- Verdict: ${result.verdict.name}")
            result.toolHowItWorks?.let {
                appendLine()
                appendLine("## Tool Workflow (AR)")
                appendLine(it.ar)
                appendLine()
                appendLine("## Tool Workflow (EN)")
                appendLine(it.en)
            }
            if (result.adaptationSteps.isNotEmpty()) {
                appendLine()
                appendLine("## Implemented Features / Steps")
                result.adaptationSteps.forEachIndexed { idx, step ->
                    appendLine("${idx + 1}. ${step.en} (${step.ar})")
                }
            }
        }

        ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            filesMap.forEach { (entryPath, content) ->
                zos.putNextEntry(ZipEntry(entryPath))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }

        val downloadsLabel = saveZipToDownloads(context, zipFile, fileName)
        ExportedBundleResult(zipFile = zipFile, downloadsLabel = downloadsLabel)
    }

    fun shareBundleZip(context: Context, zipFile: File): Result<Unit> = runCatching {
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, zipFile)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, zipFile.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, context.getString(R.string.btn_share_project_zip)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun saveZipToDownloads(context: Context, sourceFile: File, displayName: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                return "Downloads/$displayName"
            }
        }
        val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        fallbackDir.mkdirs()
        val dest = File(fallbackDir, displayName)
        sourceFile.copyTo(dest, overwrite = true)
        return dest.absolutePath
    }
}
