package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class RecordingTypeConverters {
    @TypeConverter fun fromCallType(v: CallType): String = v.name
    @TypeConverter fun toCallType(v: String): CallType = CallType.valueOf(v)

    @TypeConverter fun fromLocalStatus(v: LocalStorageStatus): String = v.name
    @TypeConverter fun toLocalStatus(v: String): LocalStorageStatus = LocalStorageStatus.valueOf(v)

    @TypeConverter fun fromBackupStatus(v: CloudBackupStatus): String = v.name
    @TypeConverter fun toBackupStatus(v: String): CloudBackupStatus = CloudBackupStatus.valueOf(v)

    @TypeConverter fun fromHistoryStatus(v: BackupHistoryStatus): String = v.name
    @TypeConverter fun toHistoryStatus(v: String): BackupHistoryStatus = BackupHistoryStatus.valueOf(v)
}

@Database(
    entities = [RecordingEntity::class, BackupHistoryEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(RecordingTypeConverters::class)
abstract class PakCallDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun backupHistoryDao(): BackupHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: PakCallDatabase? = null

        fun getInstance(context: Context): PakCallDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PakCallDatabase::class.java,
                    "pak_call_recorder.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
