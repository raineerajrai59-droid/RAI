package com.rai.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "analysis_records",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["overallSignalLevel"]),
        Index(value = ["analysisType"])
    ]
)
data class AnalysisEntity(
    @PrimaryKey
    val id: String,
    val timestampMillis: Long,
    val contentPreview: String,
    val originalContent: String,
    val analysisType: String,
    val overallSignalLevel: String,
    val totalSignalScore: Int,
    val primaryCategory: String,
    val providerMode: String,
    val payloadJson: String,
    val urlDetailJson: String? = null
)
