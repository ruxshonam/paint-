package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PaintingDao {
  @Query("SELECT * FROM paintings ORDER BY updatedAt DESC")
  fun observeAllPaintings(): Flow<List<PaintingEntity>>

  @Query("SELECT * FROM paintings WHERE id = :id LIMIT 1")
  suspend fun getPaintingById(id: String): PaintingEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPainting(entity: PaintingEntity)

  @Query("DELETE FROM paintings WHERE id = :id")
  suspend fun deletePaintingById(id: String)
}
