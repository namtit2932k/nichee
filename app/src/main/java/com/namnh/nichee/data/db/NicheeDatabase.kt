package com.namnh.nichee.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TrackEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class NicheeDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao

    companion object {
        private const val DATABASE_NAME = "nichee_library.db"

        fun create(context: Context): NicheeDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                NicheeDatabase::class.java,
                DATABASE_NAME,
            ).build()
    }
}
