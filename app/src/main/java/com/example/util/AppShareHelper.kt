package com.example.util

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.R
import java.io.File

object AppShareHelper {

    private const val SHARED_APK_NAME = "Repo2APK-v1.0.apk"

    fun prepareSelfApkFile(context: Context): File {
        val appInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
        val sourceApkPath = appInfo.publicSourceDir ?: appInfo.sourceDir
        val sourceFile = File(sourceApkPath)
        val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val targetFile = File(sharedDir, SHARED_APK_NAME)
        sourceFile.copyTo(targetFile, overwrite = true)
        return targetFile
    }

    fun shareSelfAppApk(context: Context): Result<Unit> = runCatching {
        val apkFile = prepareSelfApkFile(context)
        shareApkFile(context, apkFile).getOrThrow()
    }

    fun shareApkFile(context: Context, apkFile: File): Result<Unit> = runCatching {
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, apkFile.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, context.getString(R.string.share_app_title)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun saveSelfApkToDownloads(context: Context): Result<String> = runCatching {
        val apkFile = prepareSelfApkFile(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, SHARED_APK_NAME)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            resolver.openOutputStream(uri)?.use { out ->
                apkFile.inputStream().use { input -> input.copyTo(out) }
            }
            "Downloads/$SHARED_APK_NAME"
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            dir.mkdirs()
            val dest = File(dir, SHARED_APK_NAME)
            apkFile.copyTo(dest, overwrite = true)
            dest.absolutePath
        }
    }

    fun openDownloadsFolder(context: Context) {
        val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
