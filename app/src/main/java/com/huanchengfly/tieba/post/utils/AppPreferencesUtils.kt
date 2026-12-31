package com.huanchengfly.tieba.post.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.getBoolean
import com.huanchengfly.tieba.post.getFloat
import com.huanchengfly.tieba.post.getInt
import com.huanchengfly.tieba.post.getLong
import com.huanchengfly.tieba.post.getString
import com.huanchengfly.tieba.post.utils.ThemeUtil.TRANSLUCENT_THEME_LIGHT
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty


open class AppPreferencesUtils private constructor(ctx: Context) {
    companion object {
        const val PREDICTIVE_BACK_KEY = "predictive_back"
        const val CHECK_POST_VISIBILITY_KEY = "check_post_visibility"
        const val SUB_POST_NESTED_STYLE_KEY = "sub_post_nested_style"
        const val USE_BUILT_IN_VIDEO_PICKER_KEY = "useBuiltInVideoPicker"

        private var instance: AppPreferencesUtils? = null

        fun getInstance(context: Context): AppPreferencesUtils {
            return instance ?: AppPreferencesUtils(context).also {
                instance = it
            }
        }
    }

    private val context: Context = ctx.applicationContext ?: ctx

    private val preferencesDataStore: DataStore<Preferences>
        get() = context.dataStore

    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var snapshot: Preferences? = null

    init {
        coroutineScope.launch {
            preferencesDataStore.data.collect {
                snapshot = it
            }
        }
    }

    var userLikeLastRequestUnix by DataStoreDelegates.long(defaultValue = 0L)

    var ignoreBatteryOptimizationsDialog by DataStoreDelegates.boolean(defaultValue = false)

    var appIcon by DataStoreDelegates.string(
        defaultValue = LauncherIcons.DEFAULT_ICON,
        key = AppIconUtil.PREF_KEY_APP_ICON
    )

    var useThemedIcon by DataStoreDelegates.boolean(defaultValue = false)

    var autoSign by DataStoreDelegates.boolean(defaultValue = false, key = "auto_sign")

    var autoSignTime by DataStoreDelegates.string(
        defaultValue = "09:00",
        key = "auto_sign_time"
    )

    var blockVideo by DataStoreDelegates.boolean(defaultValue = false)

    var collectThreadSeeLz by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "collect_thread_see_lz"
    )

    var collectThreadDescSort by DataStoreDelegates.boolean(
        defaultValue = false,
        key = "collect_thread_desc_sort"
    )

    var customPrimaryColor by DataStoreDelegates.string(key = "custom_primary_color")

    var customStatusBarFontDark by DataStoreDelegates.boolean(
        defaultValue = false,
        key = "custom_status_bar_font_dark"
    )

    var toolbarPrimaryColor by DataStoreDelegates.boolean(
        defaultValue = false,
        key = "custom_toolbar_primary_color"
    )

    var defaultSortType by DataStoreDelegates.string(
        key = "default_sort_type",
        defaultValue = "0"
    )

    var darkTheme by DataStoreDelegates.string(key = "dark_theme", defaultValue = "grey_dark")

    var doNotUsePhotoPicker by DataStoreDelegates.boolean(defaultValue = false)

    var useBuiltInVideoPicker by DataStoreDelegates.boolean(
        defaultValue = false,
        key = USE_BUILT_IN_VIDEO_PICKER_KEY
    )

    var useDynamicColorTheme by DataStoreDelegates.boolean(defaultValue = false)

    var followSystemNight by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "follow_system_night"
    )

    var fontScale by DataStoreDelegates.float(defaultValue = 1.0f)

    var hideBlockedContent by DataStoreDelegates.boolean(defaultValue = false)

    var subPostNestedStyle by DataStoreDelegates.boolean(
        defaultValue = false,
        key = SUB_POST_NESTED_STYLE_KEY
    )

    var hideExplore by DataStoreDelegates.boolean(defaultValue = false)

    var hideForumIntroAndStat by DataStoreDelegates.boolean(defaultValue = false)

    var hideMedia by DataStoreDelegates.boolean(defaultValue = false)

    var hideReply by DataStoreDelegates.boolean(defaultValue = false)

    var homePageScroll by DataStoreDelegates.boolean(defaultValue = false)

    var homePageShowHistoryForum by DataStoreDelegates.boolean(defaultValue = true)

    var imageDarkenWhenNightMode by DataStoreDelegates.boolean(defaultValue = true)

    var imageLoadType by DataStoreDelegates.string(
        key = "image_load_type",
        defaultValue = "0"
    )

    var imeHeight by DataStoreDelegates.int(defaultValue = 800)

    var liftUpBottomBar by DataStoreDelegates.boolean(defaultValue = true)

    var listItemsBackgroundIntermixed by DataStoreDelegates.boolean(defaultValue = true)

    var listSingle by DataStoreDelegates.boolean(defaultValue = false)

    var littleTail by DataStoreDelegates.string(key = "little_tail")

    var loadPictureWhenScroll by DataStoreDelegates.boolean(defaultValue = true)

    var oldTheme by DataStoreDelegates.string(key = "old_theme")

    var oksignSlowMode by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "oksign_slow_mode"
    )

    var oksignUseOfficialOksign by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "oksign_use_official_oksign"
    )

    var picWatermarkType by DataStoreDelegates.string(
        defaultValue = "2",
        key = "pic_watermark_type",
    )

    var postOrReplyWarning by DataStoreDelegates.boolean(defaultValue = true)

    var checkPostVisibility by DataStoreDelegates.boolean(
        defaultValue = true,
        key = CHECK_POST_VISIBILITY_KEY
    )

    var radius by DataStoreDelegates.int(defaultValue = 8)

    var signDay by DataStoreDelegates.int(defaultValue = -1, key = "sign_day")

    var showBlockTip by DataStoreDelegates.boolean(defaultValue = true)

    var showBothUsernameAndNickname by DataStoreDelegates.boolean(
        defaultValue = false,
        key = "show_both_username_and_nickname"
    )

    var predictiveBack by DataStoreDelegates.boolean(
        defaultValue = true,
        key = PREDICTIVE_BACK_KEY
    )

    var showLevelName by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "show_level_name"
    )

    var showExperimentalFeatures by DataStoreDelegates.boolean(defaultValue = false)

    var showShortcutInThread by DataStoreDelegates.boolean(defaultValue = true)

    var showTopForumInNormalList by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "show_top_forum_in_normal_list"
    )

    var statusBarDarker by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "status_bar_darker"
    )

    var theme by DataStoreDelegates.string(defaultValue = ThemeUtil.THEME_DEFAULT)

    var translucentBackgroundAlpha by DataStoreDelegates.int(
        defaultValue = 255,
        key = "translucent_background_alpha"
    )

    var translucentBackgroundBlur by DataStoreDelegates.int(key = "translucent_background_blur")

    var translucentBackgroundTheme by DataStoreDelegates.int(
        defaultValue = TRANSLUCENT_THEME_LIGHT,
        key = "translucent_background_theme"
    )

    var translucentThemeBackgroundPath by DataStoreDelegates.string(key = "translucent_theme_background_path")

    var translucentPrimaryColor by DataStoreDelegates.string(key = "translucent_primary_color")

    var useCustomTabs by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "use_custom_tabs"
    )

    var useWebView by DataStoreDelegates.boolean(defaultValue = true, key = "use_webview")

    private object DataStoreDelegates {
        private fun <T> create(
            defaultValue: T,
            key: String?,
            readSnapshot: (Preferences, String) -> T,
            readFallback: (DataStore<Preferences>, String) -> T,
            writeValue: (androidx.datastore.preferences.core.MutablePreferences, String, T) -> Unit
        ) = object : ReadWriteProperty<AppPreferencesUtils, T> {
            private val pendingWrites = AtomicInteger(0)
            @Volatile private var fallbackInitialized = false
            @Volatile private var fallbackValue: T = defaultValue
            @Volatile private var localOverride: T = defaultValue
            @Volatile private var awaitingSnapshot: Preferences? = null

            override fun getValue(thisRef: AppPreferencesUtils, property: KProperty<*>): T {
                val finalKey = key ?: property.name
                if (pendingWrites.get() > 0) {
                    return localOverride
                }
                val snap = thisRef.snapshot
                val awaiting = awaitingSnapshot
                if (awaiting != null) {
                    if (snap === awaiting) {
                        return localOverride
                    }
                    awaitingSnapshot = null
                }
                if (snap != null) {
                    return readSnapshot(snap, finalKey)
                }
                if (!fallbackInitialized) {
                    fallbackValue = readFallback(thisRef.preferencesDataStore, finalKey)
                    fallbackInitialized = true
                }
                return fallbackValue
            }

            override fun setValue(
                thisRef: AppPreferencesUtils,
                property: KProperty<*>,
                value: T
            ) {
                val finalKey = key ?: property.name
                localOverride = value
                fallbackValue = value
                fallbackInitialized = true
                pendingWrites.incrementAndGet()
                thisRef.coroutineScope.launch {
                    try {
                        thisRef.preferencesDataStore.edit {
                            writeValue(it, finalKey, value)
                        }
                    } finally {
                        val currentSnap = thisRef.snapshot
                        awaitingSnapshot =
                            if (currentSnap != null && readSnapshot(currentSnap, finalKey) != value) {
                                currentSnap
                            } else {
                                null
                            }
                        pendingWrites.decrementAndGet()
                    }
                }
            }
        }

        fun int(defaultValue: Int = 0, key: String? = null) = create(
            defaultValue = defaultValue,
            key = key,
            readSnapshot = { prefs, k -> prefs[intPreferencesKey(k)] ?: defaultValue },
            readFallback = { ds, k -> ds.getInt(k, defaultValue) },
            writeValue = { prefs, k, v -> prefs[intPreferencesKey(k)] = v }
        )

        fun string(defaultValue: String? = null, key: String? = null) = create(
            defaultValue = defaultValue,
            key = key,
            readSnapshot = { prefs, k -> prefs[stringPreferencesKey(k)] ?: defaultValue },
            readFallback = { ds, k -> ds.getString(k) ?: defaultValue },
            writeValue = { prefs, k, v ->
                val prefKey = stringPreferencesKey(k)
                if (v == null) prefs.remove(prefKey) else prefs[prefKey] = v
            }
        )

        fun float(defaultValue: Float = 0F, key: String? = null) = create(
            defaultValue = defaultValue,
            key = key,
            readSnapshot = { prefs, k -> prefs[floatPreferencesKey(k)] ?: defaultValue },
            readFallback = { ds, k -> ds.getFloat(k, defaultValue) },
            writeValue = { prefs, k, v -> prefs[floatPreferencesKey(k)] = v }
        )

        fun long(defaultValue: Long = 0L, key: String? = null) = create(
            defaultValue = defaultValue,
            key = key,
            readSnapshot = { prefs, k -> prefs[longPreferencesKey(k)] ?: defaultValue },
            readFallback = { ds, k -> ds.getLong(k, defaultValue) },
            writeValue = { prefs, k, v -> prefs[longPreferencesKey(k)] = v }
        )

        fun boolean(defaultValue: Boolean = false, key: String? = null) = create(
            defaultValue = defaultValue,
            key = key,
            readSnapshot = { prefs, k -> prefs[booleanPreferencesKey(k)] ?: defaultValue },
            readFallback = { ds, k -> ds.getBoolean(k, defaultValue) },
            writeValue = { prefs, k, v -> prefs[booleanPreferencesKey(k)] = v }
        )
    }
}

val Context.appPreferences: AppPreferencesUtils
    get() = AppPreferencesUtils.getInstance(this)