package com.aeroflow.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CustomGestureEntity::class,
        AppProfileEntity::class,
        GestureHistoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AeroFlowDatabase : RoomDatabase() {
    abstract fun customGestureDao(): CustomGestureDao
    abstract fun appProfileDao(): AppProfileDao
    abstract fun gestureHistoryDao(): GestureHistoryDao

    companion object {
        private const val DATABASE_NAME = "aeroflow.db"

        @Volatile
        private var INSTANCE: AeroFlowDatabase? = null

        fun getInstance(context: Context): AeroFlowDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AeroFlowDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
