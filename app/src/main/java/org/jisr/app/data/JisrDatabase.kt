package org.jisr.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TextEntity::class, PronunciationEntry::class],
    version = 1,
    exportSchema = false
)
abstract class JisrDatabase : RoomDatabase() {

    abstract fun textDao(): TextDao

    companion object {
        @Volatile
        private var instance: JisrDatabase? = null

        fun get(context: Context): JisrDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    JisrDatabase::class.java,
                    "jisr.db",
                ).build().also { instance = it }
            }
    }
}
