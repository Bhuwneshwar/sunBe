package com.sunbe.voice.data.repository

import com.sunbe.voice.data.local.AppSettingsEntity
import com.sunbe.voice.data.local.CommandLogEntity
import com.sunbe.voice.data.local.SunBeDatabase
import com.sunbe.voice.data.local.VoicePhraseEntity
import com.sunbe.voice.data.local.VoiceProfileEntity
import com.sunbe.voice.domain.VoiceTemplate
import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.domain.model.TriggerSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import java.security.MessageDigest
import java.security.SecureRandom

class SunBeRepository(private val db: SunBeDatabase) {

    val settingsFlow: Flow<AppSettingsEntity> = db.settingsDao().observe().map { it ?: AppSettingsEntity() }
    val profilesFlow: Flow<List<VoiceProfileEntity>> = db.profileDao().observeAll()
    val activeProfileFlow: Flow<VoiceProfileEntity?> = db.profileDao().observeActive()
    val activePhrasesFlow: Flow<List<VoicePhraseEntity>> = db.phraseDao().observeForActiveProfile()
    val logsFlow: Flow<List<CommandLogEntity>> = db.logDao().observeRecent()

    suspend fun ensureDefaultsSeeded() {
        if (db.settingsDao().get() == null) {
            db.settingsDao().upsert(AppSettingsEntity())
        }
        if (db.profileDao().count() == 0) {
            val defaultId = db.profileDao().insert(
                VoiceProfileEntity(name = "Primary Voice", languageTag = "en", isActive = true)
            )
            seedStarterPhrases(defaultId)
        }
    }

    private suspend fun seedStarterPhrases(profileId: Long) {
        val starters = listOf(
            VoicePhraseEntity(profileId = profileId, action = CommandAction.LOCK_SCREEN, phraseText = "Lock my phone"),
            VoicePhraseEntity(profileId = profileId, action = CommandAction.LOCK_SCREEN, phraseText = "फ़ोन लॉक करो"),
            VoicePhraseEntity(profileId = profileId, action = CommandAction.UNLOCK_SCREEN, phraseText = "Hey sunBe wake up"),
            VoicePhraseEntity(profileId = profileId, action = CommandAction.UNLOCK_SCREEN, phraseText = "अनलॉक करो"),
            VoicePhraseEntity(profileId = profileId, action = CommandAction.FIND_PHONE, phraseText = "Where is my phone"),
            VoicePhraseEntity(profileId = profileId, action = CommandAction.FIND_PHONE, phraseText = "मेरा फ़ोन कहाँ है")
        )
        starters.forEach { db.phraseDao().insert(it) }
    }

    suspend fun getSettings(): AppSettingsEntity {
        return db.settingsDao().get() ?: AppSettingsEntity().also { db.settingsDao().upsert(it) }
    }

    suspend fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity): AppSettingsEntity {
        val updated = transform(getSettings())
        db.settingsDao().upsert(updated)
        return updated
    }

    suspend fun createProfile(name: String, languageTag: String): Long {
        val id = db.profileDao().insert(
            VoiceProfileEntity(name = name.trim(), languageTag = languageTag, isActive = false)
        )
        return id
    }

    suspend fun switchActiveProfile(profileId: Long) {
        db.profileDao().setActive(profileId)
    }

    suspend fun deleteProfile(profile: VoiceProfileEntity) {
        val wasActive = profile.isActive
        db.profileDao().delete(profile)
        if (wasActive) {
            val remaining = db.profileDao().getActive()
            if (remaining == null) {
                // Ensure one profile stays active if any exist
                ensureDefaultsSeeded()
            }
        }
    }

    suspend fun addPhrase(action: CommandAction, phraseText: String): Long {
        ensureDefaultsSeeded()
        val active = db.profileDao().getActive() ?: return -1L
        return db.phraseDao().insert(
            VoicePhraseEntity(
                profileId = active.id,
                action = action,
                phraseText = phraseText.trim()
            )
        )
    }

    suspend fun saveTrainedTemplate(phraseId: Long, vectors: List<FloatArray>, sampleCount: Int) {
        val encoded = encodeMfccVectors(vectors)
        db.phraseDao().updateTemplate(
            phraseId = phraseId,
            templateJson = encoded,
            sampleCount = sampleCount,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun setPhraseEnabled(phraseId: Long, enabled: Boolean) {
        db.phraseDao().setEnabled(phraseId, enabled, System.currentTimeMillis())
    }

    suspend fun deletePhrase(phrase: VoicePhraseEntity) {
        db.phraseDao().delete(phrase)
    }

    suspend fun getActiveTemplates(): List<VoiceTemplate> {
        return db.phraseDao().getEnabledForActiveProfile()
            .filter { it.isVoiceTrained }
            .mapNotNull { entity ->
                val vectors = decodeMfccVectors(entity.mfccTemplateJson)
                if (vectors.isEmpty()) null
                else VoiceTemplate(
                    phraseId = entity.id,
                    action = entity.action,
                    phraseText = entity.phraseText,
                    mfccVectors = vectors
                )
            }
    }

    suspend fun getActiveEnabledPhrases(): List<VoicePhraseEntity> {
        return db.phraseDao().getEnabledForActiveProfile()
    }

    suspend fun logCommand(
        action: CommandAction,
        source: TriggerSource,
        matchedPhrase: String,
        confidence: Float,
        latencyMs: Long,
        succeeded: Boolean,
        note: String = ""
    ) {
        db.logDao().insert(
            CommandLogEntity(
                action = action,
                triggerSource = source,
                matchedPhrase = matchedPhrase,
                confidence = confidence,
                latencyMs = latencyMs,
                succeeded = succeeded,
                note = note
            )
        )
    }

    suspend fun clearLogs() = db.logDao().clearAll()

    suspend fun setOverlayPin(pin: String) {
        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltHex = saltBytes.toHex()
        val hashHex = sha256Hex("$saltHex:$pin")
        updateSettings {
            it.copy(
                overlayPinSalt = saltHex,
                overlayPinHash = hashHex,
                overlayLockEnabled = true
            )
        }
    }

    suspend fun verifyOverlayPin(pin: String): Boolean {
        val settings = getSettings()
        if (settings.overlayPinHash.isBlank() || settings.overlayPinSalt.isBlank()) return true
        val candidate = sha256Hex("${settings.overlayPinSalt}:$pin")
        return candidate == settings.overlayPinHash
    }

    companion object {
        fun encodeMfccVectors(vectors: List<FloatArray>): String {
            val outer = JSONArray()
            for (frame in vectors) {
                val inner = JSONArray()
                for (v in frame) {
                    // Round to 3 decimals to keep Room storage compact
                    inner.put(((v * 1000f).toInt()) / 1000.0)
                }
                outer.put(inner)
            }
            return outer.toString()
        }

        fun decodeMfccVectors(json: String): List<FloatArray> {
            if (json.isBlank()) return emptyList()
            return try {
                val outer = JSONArray(json)
                List(outer.length()) { i ->
                    val inner = outer.getJSONArray(i)
                    FloatArray(inner.length()) { j -> inner.getDouble(j).toFloat() }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.toHex()
        }

        private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    }
}
