package com.sunbe.voice.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.sunbe.voice.domain.model.AppLanguage
import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.domain.model.LockMethod
import com.sunbe.voice.domain.model.SensitivityLevel
import com.sunbe.voice.domain.model.TriggerSource

class SunBeConverters {
    @TypeConverter fun fromAction(v: CommandAction): String = v.name
    @TypeConverter fun toAction(v: String): CommandAction = CommandAction.valueOf(v)

    @TypeConverter fun fromSource(v: TriggerSource): String = v.name
    @TypeConverter fun toSource(v: String): TriggerSource = TriggerSource.valueOf(v)

    @TypeConverter fun fromSensitivity(v: SensitivityLevel): String = v.name
    @TypeConverter fun toSensitivity(v: String): SensitivityLevel = SensitivityLevel.valueOf(v)

    @TypeConverter fun fromLockMethod(v: LockMethod): String = v.name
    @TypeConverter fun toLockMethod(v: String): LockMethod = LockMethod.valueOf(v)

    @TypeConverter fun fromLanguage(v: AppLanguage): String = v.name
    @TypeConverter fun toLanguage(v: String): AppLanguage = AppLanguage.valueOf(v)
}

@Database(
    entities = [
        VoiceProfileEntity::class,
        VoicePhraseEntity::class,
        CommandLogEntity::class,
        AppSettingsEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(SunBeConverters::class)
abstract class SunBeDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun phraseDao(): PhraseDao
    abstract fun logDao(): LogDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        fun build(context: Context): SunBeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                SunBeDatabase::class.java,
                "sunbe_local.db"
            ).build()
        }
    }
}
