package com.sunbe.voice.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sunbe.voice.domain.model.CommandAction
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM voice_profiles ORDER BY id ASC")
    fun observeAll(): Flow<List<VoiceProfileEntity>>

    @Query("SELECT * FROM voice_profiles WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<VoiceProfileEntity?>

    @Query("SELECT * FROM voice_profiles WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): VoiceProfileEntity?

    @Query("SELECT COUNT(*) FROM voice_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: VoiceProfileEntity): Long

    @Query("UPDATE voice_profiles SET isActive = CASE WHEN id = :profileId THEN 1 ELSE 0 END")
    suspend fun setActive(profileId: Long)

    @Delete
    suspend fun delete(profile: VoiceProfileEntity)
}

@Dao
interface PhraseDao {
    @Query("SELECT * FROM voice_phrases WHERE profileId = :profileId ORDER BY action ASC, id ASC")
    fun observeForProfile(profileId: Long): Flow<List<VoicePhraseEntity>>

    @Query("SELECT * FROM voice_phrases WHERE profileId = :profileId AND isEnabled = 1")
    suspend fun getEnabledForProfile(profileId: Long): List<VoicePhraseEntity>

    @Query("SELECT vp.* FROM voice_phrases vp INNER JOIN voice_profiles p ON vp.profileId = p.id WHERE p.isActive = 1 AND vp.isEnabled = 1")
    suspend fun getEnabledForActiveProfile(): List<VoicePhraseEntity>

    @Query("SELECT vp.* FROM voice_phrases vp INNER JOIN voice_profiles p ON vp.profileId = p.id WHERE p.isActive = 1 ORDER BY vp.action ASC, vp.id ASC")
    fun observeForActiveProfile(): Flow<List<VoicePhraseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(phrase: VoicePhraseEntity): Long

    @Update
    suspend fun update(phrase: VoicePhraseEntity)

    @Delete
    suspend fun delete(phrase: VoicePhraseEntity)

    @Query("UPDATE voice_phrases SET mfccTemplateJson = :templateJson, sampleCount = :sampleCount, updatedAtMs = :updatedAt WHERE id = :phraseId")
    suspend fun updateTemplate(phraseId: Long, templateJson: String, sampleCount: Int, updatedAt: Long)

    @Query("UPDATE voice_phrases SET isEnabled = :enabled, updatedAtMs = :updatedAt WHERE id = :phraseId")
    suspend fun setEnabled(phraseId: Long, enabled: Boolean, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM voice_phrases WHERE profileId = :profileId AND action = :action")
    suspend fun countForAction(profileId: Long, action: CommandAction): Int
}

@Dao
interface LogDao {
    @Query("SELECT * FROM command_logs ORDER BY timestampMs DESC LIMIT 200")
    fun observeRecent(): Flow<List<CommandLogEntity>>

    @Insert
    suspend fun insert(log: CommandLogEntity): Long

    @Query("DELETE FROM command_logs")
    suspend fun clearAll()
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observe(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun get(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)
}
