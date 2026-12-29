package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.models.database.Block.Companion.getKeywords
import com.huanchengfly.tieba.post.toJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale

@Serializable
data class SettingsBackupData(
    val version: Int = SettingsBackupManager.CURRENT_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val preferences: List<BackupPreferenceEntry> = emptyList(),
    val blocks: List<BackupBlockEntry> = emptyList(),
)

@Serializable
data class BackupPreferenceEntry(
    val key: String,
    val type: String, // "boolean", "int", "long", "float", "double", "string", "string_set"
    val value: String? = null,
    val values: List<String>? = null,
)

@Serializable
data class BackupBlockEntry(
    val category: Int,
    val type: Int,
    val keywords: List<String> = emptyList(),
    val username: String? = null,
    val uid: String? = null,
)

data class ExportSummary(
    val preferenceCount: Int,
    val blockCount: Int,
)

data class ImportSummary(
    val preferenceCount: Int,
    val blockCount: Int,
)

object SettingsBackupManager {
    const val CURRENT_VERSION = 1
    private const val MAX_BACKUP_BYTES = 2 * 1024 * 1024 // 2 MB

    private const val TYPE_BOOLEAN = "boolean"
    private const val TYPE_INT = "int"
    private const val TYPE_LONG = "long"
    private const val TYPE_FLOAT = "float"
    private const val TYPE_DOUBLE = "double"
    private const val TYPE_STRING = "string"
    private const val TYPE_STRING_SET = "string_set"

    private val EXCLUDED_PREF_KEYS = setOf(
        "userLikeLastRequestUnix",
        "sign_day",
        "imeHeight",
        "translucent_theme_background_path",
        "old_theme",
    )

    private val SENSITIVE_KEY_TOKENS = listOf(
        "bduss",
        "stoken",
        "token",
        "cookie",
        "tbs",
        "password",
        "uid",
        "account",
    )

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeToJson(data: SettingsBackupData): String = json.encodeToString(data)

    fun decodeFromJson(rawJson: String): Result<SettingsBackupData> = runCatching {
        if (rawJson.isBlank()) {
            throw IllegalArgumentException("Backup file is empty")
        }
        val decoded = json.decodeFromString<SettingsBackupData>(rawJson)
        if (decoded.version <= 0 || decoded.version > CURRENT_VERSION) {
            throw IllegalArgumentException("Unsupported backup version: ${decoded.version}")
        }
        decoded
    }

    internal fun isExcludedPreferenceKey(key: String): Boolean {
        if (key in EXCLUDED_PREF_KEYS) return true
        val lower = key.lowercase(Locale.ROOT)
        return SENSITIVE_KEY_TOKENS.any { token -> lower.contains(token) }
    }

    internal fun dedupBlocksToImport(
        existing: List<BackupBlockEntry>,
        incoming: List<BackupBlockEntry>,
    ): List<BackupBlockEntry> {
        val seenKeys = mutableSetOf<BlockIdentityKey>()
        existing.forEach { entry ->
            normalizeBlockEntry(entry)?.let { normalized ->
                seenKeys.add(normalized.identityKey())
            }
        }
        val result = mutableListOf<BackupBlockEntry>()
        incoming.forEach { entry ->
            val normalized = normalizeBlockEntry(entry) ?: return@forEach
            val key = normalized.identityKey()
            if (seenKeys.add(key)) {
                result.add(normalized)
            }
        }
        return result
    }

    suspend fun exportToUri(context: Context, uri: Uri): Result<ExportSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val preferencesSnapshot = context.dataStore.data.first()
                val prefEntries = preferencesSnapshot.asMap().mapNotNull { (key, value) ->
                    if (isExcludedPreferenceKey(key.name)) {
                        return@mapNotNull null
                    }
                    toBackupPreferenceEntry(key.name, value)
                }
                val blockEntries = BlockManager.rules.value.mapNotNull { block ->
                    normalizeBlockEntry(block.toBackupEntry())
                }
                val payload = SettingsBackupData(
                    version = CURRENT_VERSION,
                    exportedAt = System.currentTimeMillis(),
                    preferences = prefEntries,
                    blocks = blockEntries,
                )
                val encoded = encodeToJson(payload)
                val outputStream = context.contentResolver.openOutputStream(uri)
                    ?: throw IOException("Unable to open output stream")
                outputStream.use { stream ->
                    stream.write(encoded.toByteArray(Charsets.UTF_8))
                    stream.flush()
                }
                ExportSummary(
                    preferenceCount = prefEntries.size,
                    blockCount = blockEntries.size,
                )
            }
        }

    suspend fun importFromUri(context: Context, uri: Uri): Result<ImportSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Unable to open input stream")
                val rawJson = inputStream.use { stream ->
                    readUtf8Bounded(stream, MAX_BACKUP_BYTES)
                }
                val backup = decodeFromJson(rawJson).getOrThrow()

                val prefsToApply = backup.preferences.filter { !isExcludedPreferenceKey(it.key) }
                var appliedPrefCount = 0
                if (prefsToApply.isNotEmpty()) {
                    context.dataStore.edit { mutablePrefs ->
                        prefsToApply.forEach { entry ->
                            if (applyPreferenceEntry(mutablePrefs, entry)) {
                                appliedPrefCount++
                            }
                        }
                    }
                }

                val existingBlocks = BlockManager.rules.value.map { it.toBackupEntry() }
                val blocksToAdd = dedupBlocksToImport(existingBlocks, backup.blocks)
                blocksToAdd.forEach { entry ->
                    val block = Block(
                        category = entry.category,
                        type = entry.type,
                        keywords = if (entry.type == Block.TYPE_KEYWORD) entry.keywords.toJson() else null,
                        username = entry.username,
                        uid = entry.uid,
                    )
                    BlockManager.addBlock(block)
                }

                ImportSummary(
                    preferenceCount = appliedPrefCount,
                    blockCount = blocksToAdd.size,
                )
            }
        }

    private fun toBackupPreferenceEntry(key: String, value: Any): BackupPreferenceEntry? =
        when (value) {
            is Boolean -> BackupPreferenceEntry(key = key, type = TYPE_BOOLEAN, value = value.toString())
            is Int -> BackupPreferenceEntry(key = key, type = TYPE_INT, value = value.toString())
            is Long -> BackupPreferenceEntry(key = key, type = TYPE_LONG, value = value.toString())
            is Float -> BackupPreferenceEntry(key = key, type = TYPE_FLOAT, value = value.toString())
            is Double -> BackupPreferenceEntry(key = key, type = TYPE_DOUBLE, value = value.toString())
            is String -> BackupPreferenceEntry(key = key, type = TYPE_STRING, value = value)
            is Set<*> -> BackupPreferenceEntry(
                key = key,
                type = TYPE_STRING_SET,
                values = value.filterIsInstance<String>().sorted(),
            )
            else -> null
        }

    private fun applyPreferenceEntry(
        mutablePrefs: MutablePreferences,
        entry: BackupPreferenceEntry,
    ): Boolean {
        if (entry.key.isBlank()) return false
        return when (entry.type) {
            TYPE_BOOLEAN -> {
                val parsed = entry.value?.toBooleanStrictOrNull() ?: return false
                mutablePrefs[booleanPreferencesKey(entry.key)] = parsed
                true
            }
            TYPE_INT -> {
                val parsed = entry.value?.toIntOrNull() ?: return false
                mutablePrefs[intPreferencesKey(entry.key)] = parsed
                true
            }
            TYPE_LONG -> {
                val parsed = entry.value?.toLongOrNull() ?: return false
                mutablePrefs[longPreferencesKey(entry.key)] = parsed
                true
            }
            TYPE_FLOAT -> {
                val parsed = entry.value?.toFloatOrNull()?.takeIf { it.isFinite() } ?: return false
                mutablePrefs[floatPreferencesKey(entry.key)] = parsed
                true
            }
            TYPE_DOUBLE -> {
                val parsed = entry.value?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return false
                mutablePrefs[doublePreferencesKey(entry.key)] = parsed
                true
            }
            TYPE_STRING -> {
                val parsed = entry.value ?: return false
                mutablePrefs[stringPreferencesKey(entry.key)] = parsed
                true
            }
            TYPE_STRING_SET -> {
                val parsed = entry.values?.toSet() ?: return false
                mutablePrefs[stringSetPreferencesKey(entry.key)] = parsed
                true
            }
            else -> false
        }
    }

    private fun Block.toBackupEntry(): BackupBlockEntry = BackupBlockEntry(
        category = category,
        type = type,
        keywords = if (type == Block.TYPE_KEYWORD) {
            runCatching { getKeywords() }.getOrDefault(emptyList())
        } else {
            emptyList()
        },
        username = username,
        uid = uid,
    )

    private fun normalizeBlockEntry(entry: BackupBlockEntry): BackupBlockEntry? {
        if (entry.category != Block.CATEGORY_BLACK_LIST && entry.category != Block.CATEGORY_WHITE_LIST) {
            return null
        }
        return when (entry.type) {
            Block.TYPE_KEYWORD -> {
                val normalizedKeywords = entry.keywords
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                if (normalizedKeywords.isEmpty()) {
                    null
                } else {
                    BackupBlockEntry(
                        category = entry.category,
                        type = Block.TYPE_KEYWORD,
                        keywords = normalizedKeywords,
                    )
                }
            }
            Block.TYPE_USER -> {
                val normalizedUid = entry.uid?.trim()?.takeIf { it.isNotEmpty() && it != "0" }
                val normalizedUsername = entry.username?.trim()?.takeIf { it.isNotEmpty() }
                if (normalizedUid == null && normalizedUsername == null) {
                    null
                } else {
                    BackupBlockEntry(
                        category = entry.category,
                        type = Block.TYPE_USER,
                        username = normalizedUsername,
                        uid = normalizedUid,
                    )
                }
            }
            else -> null
        }
    }

    private data class BlockIdentityKey(
        val category: Int,
        val type: Int,
        val sortedKeywords: List<String>,
        val uid: String?,
        val username: String?,
    )

    private fun BackupBlockEntry.identityKey(): BlockIdentityKey = BlockIdentityKey(
        category = category,
        type = type,
        sortedKeywords = keywords.sorted(),
        uid = uid,
        username = username,
    )

    private fun readUtf8Bounded(inputStream: InputStream, maxBytes: Int): String {
        val buffer = ByteArray(8192)
        val output = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("Backup file exceeds maximum supported size")
            }
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }
}
