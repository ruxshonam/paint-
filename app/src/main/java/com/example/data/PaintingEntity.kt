package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "paintings")
data class PaintingEntity(
    @PrimaryKey val id: String,
    val title: String,
    val strokeCount: Int,
    val vertexCount: Int,
    val triangleCount: Int,
    val accentColorArgb: Int,
    val updatedAt: Long,
    val createdAt: Long,
)
