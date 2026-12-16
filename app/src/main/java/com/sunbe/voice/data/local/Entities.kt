package com.sunbe.voice.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.sunbe.voice.domain.model.AppLanguage
import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.domain.model.LockMethod
import com.sunbe.voice.domain.model.SensitivityLevel
import com.sunbe.voice.domain.model.TriggerSource

@Entity(tableName = "voice_profiles")
data class VoiceProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val languageTag: String = "en",
    val isActive: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "voice_phrases",
    foreignKeys = [
        ForeignKey(
            entity = VoiceProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("profileId"), Index("action")]
)
data class VoicePhraseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val action: CommandAction,
    val phraseText: String,
    val mfccTemplateJson: String = "",
    val sampleCount: Int = 0,
    val isEnabled: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val isVoiceTrained: Boolean
        get() = mfccTemplateJson.isNotBlank() && sampleCount > 0
}

@Entity(tableName = "command_logs")
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long = System.currentTimeMillis(),
    val action: CommandAction,
    val triggerSource: TriggerSource,
    val matchedPhrase: String,
    val confidence: Float,
    val latencyMs: Long,
    val succeeded: Boolean,
    val note: String = ""
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val listeningEnabled: Boolean = false,
    val clapDetectionEnabled: Boolean = true,
    val clapSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
    val voiceSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
    val offlineAsrAssistEnabled: Boolean = true,
    val lockMethod: LockMethod = LockMethod.ACCESSIBILITY_PREFERRED,
    val overlayLockEnabled: Boolean = false,
    val overlayPinHash: String = "",
    val overlayPinSalt: String = "",
    val findPhoneMaxVolume: Boolean = true,
    val findPhoneFlashlight: Boolean = true,
    val findPhoneScreenStrobe: Boolean = true,
    val findPhoneVibrate: Boolean = true,
    val findPhoneRingtoneUri: String = "",
    val autoStartOnBoot: Boolean = true,
    val darkThemeMode: Int = 0, // 0 = Follow System, 1 = Dark, 2 = Light
    val appLanguage: AppLanguage = AppLanguage.ENGLISH
)
