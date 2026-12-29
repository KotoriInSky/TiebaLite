package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.models.database.Block
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupManagerTest {

    @Test
    fun roundTripEncodeAndDecode_preservesAllPreferenceTypesAndBlocks() {
        val original = SettingsBackupData(
            version = SettingsBackupManager.CURRENT_VERSION,
            exportedAt = 1700000000000L,
            preferences = listOf(
                BackupPreferenceEntry(key = "hide_reply", type = "boolean", value = "true"),
                BackupPreferenceEntry(key = "radius", type = "int", value = "12"),
                BackupPreferenceEntry(key = "last_sync", type = "long", value = "9876543210"),
                BackupPreferenceEntry(key = "font_scale", type = "float", value = "1.25"),
                BackupPreferenceEntry(key = "ratio", type = "double", value = "0.75"),
                BackupPreferenceEntry(key = "theme", type = "string", value = "blue"),
                BackupPreferenceEntry(key = "tags", type = "string_set", values = listOf("a", "b")),
            ),
            blocks = listOf(
                BackupBlockEntry(
                    category = Block.CATEGORY_BLACK_LIST,
                    type = Block.TYPE_KEYWORD,
                    keywords = listOf("spam", "ad"),
                ),
                BackupBlockEntry(
                    category = Block.CATEGORY_WHITE_LIST,
                    type = Block.TYPE_USER,
                    username = "alice",
                    uid = "12345",
                ),
            ),
        )

        val encoded = SettingsBackupManager.encodeToJson(original)
        val decoded = SettingsBackupManager.decodeFromJson(encoded).getOrThrow()

        assertEquals(original, decoded)
    }

    @Test
    fun isExcludedPreferenceKey_excludesSensitiveAndTransientKeys() {
        val excluded = listOf(
            "bduss",
            "BDUSS_cache",
            "stoken",
            "user_token",
            "cookie_jar",
            "tbs",
            "saved_password",
            "current_uid",
            "account_name",
            "userLikeLastRequestUnix",
            "sign_day",
            "imeHeight",
            "translucent_theme_background_path",
            "old_theme",
        )
        excluded.forEach { key ->
            assertTrue("Expected $key to be excluded", SettingsBackupManager.isExcludedPreferenceKey(key))
        }

        val allowed = listOf(
            "theme",
            "fontScale",
            "hideBlockedContent",
            "auto_sign",
            "use_webview",
        )
        allowed.forEach { key ->
            assertFalse("Expected $key to be allowed", SettingsBackupManager.isExcludedPreferenceKey(key))
        }
    }

    @Test
    fun decodeFromJson_rejectsInvalidAndUnsupportedVersions() {
        assertTrue(SettingsBackupManager.decodeFromJson("").isFailure)
        assertTrue(SettingsBackupManager.decodeFromJson("   ").isFailure)
        assertTrue(SettingsBackupManager.decodeFromJson("{not valid json").isFailure)
        assertTrue(SettingsBackupManager.decodeFromJson("""{"version": 0}""").isFailure)
        assertTrue(SettingsBackupManager.decodeFromJson("""{"version": -2}""").isFailure)
        val futureVersion = SettingsBackupManager.CURRENT_VERSION + 1
        assertTrue(SettingsBackupManager.decodeFromJson("""{"version": $futureVersion}""").isFailure)
    }

    @Test
    fun dedupBlocksToImport_filtersInvalidAndDuplicateRules() {
        val existing = listOf(
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_KEYWORD,
                keywords = listOf("spam", "ad"),
            ),
            BackupBlockEntry(
                category = Block.CATEGORY_WHITE_LIST,
                type = Block.TYPE_USER,
                username = "alice",
                uid = "12345",
            ),
        )

        val incoming = listOf(
            // Duplicate of existing keyword rule with different order and whitespace
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_KEYWORD,
                keywords = listOf(" ad ", "spam", " "),
            ),
            // Invalid empty keyword rules
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_KEYWORD,
                keywords = emptyList(),
            ),
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_KEYWORD,
                keywords = listOf("   ", "\t"),
            ),
            // Invalid user rules (blank uid+username or uid="0" with blank username)
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_USER,
                username = "  ",
                uid = "",
            ),
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_USER,
                username = null,
                uid = "0",
            ),
            // Duplicate of existing user rule
            BackupBlockEntry(
                category = Block.CATEGORY_WHITE_LIST,
                type = Block.TYPE_USER,
                username = "alice",
                uid = "12345",
            ),
            // Invalid category and type
            BackupBlockEntry(
                category = 999,
                type = Block.TYPE_KEYWORD,
                keywords = listOf("valid"),
            ),
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = 99,
                keywords = listOf("valid"),
            ),
            // Valid new keyword rule + duplicate within incoming
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_KEYWORD,
                keywords = listOf("news", "clickbait"),
            ),
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_KEYWORD,
                keywords = listOf("clickbait", "news"),
            ),
            // Valid new user rule
            BackupBlockEntry(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_USER,
                username = "bob",
                uid = "67890",
            ),
        )

        val toImport = SettingsBackupManager.dedupBlocksToImport(existing, incoming)
        assertEquals(
            listOf(
                BackupBlockEntry(
                    category = Block.CATEGORY_BLACK_LIST,
                    type = Block.TYPE_KEYWORD,
                    keywords = listOf("news", "clickbait"),
                ),
                BackupBlockEntry(
                    category = Block.CATEGORY_BLACK_LIST,
                    type = Block.TYPE_USER,
                    username = "bob",
                    uid = "67890",
                ),
            ),
            toImport,
        )
    }
}
