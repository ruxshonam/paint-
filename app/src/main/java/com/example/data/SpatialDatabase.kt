package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [PaintingEntity::class], version = 1, exportSchema = false)
abstract class SpatialDatabase : RoomDatabase() {
  abstract fun paintingDao(): PaintingDao

  companion object {
    @Volatile private var instance: SpatialDatabase? = null

    fun getInstance(context: Context): SpatialDatabase {
      return instance
          ?: synchronized(this) {
            instance
                ?: Room.databaseBuilder(
                        context.applicationContext,
                        SpatialDatabase::class.java,
                        "spatial_brush.db",
                    )
                    .build()
                    .also { instance = it }
          }
    }
  }
}
