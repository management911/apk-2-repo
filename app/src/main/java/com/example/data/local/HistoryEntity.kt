package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "inspection_history")
data class HistoryEntity(
    @PrimaryKey val fullName: String,
    val owner: String,
    val repo: String,
    val htmlUrl: String,
    val description: String,
    val avatarUrl: String?,
    val verdictName: String,
    val stackName: String,
    val canConvert: Boolean,
    val stars: Int,
    val primaryLanguage: String?,
    val releaseApkCount: Int,
    val snapshotJson: String,
    val inspectedAtMillis: Long,
)
