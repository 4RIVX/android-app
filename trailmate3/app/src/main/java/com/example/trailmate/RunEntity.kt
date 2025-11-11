package com.example.trailmate

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "runs")
data class RunEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    val timestamp: Long,
    val durationMillis: Long,
    val distanceMeters: Float,
    val avgSpeedKmh: Float,
    val calories: Int,
    val routeCoordinates: String,
    val isSynced: Boolean = false
)
