package com.yangyx.AnchorTerm.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yangyx.AnchorTerm.model.AppLanguage
import com.yangyx.AnchorTerm.model.AppLockMode
import com.yangyx.AnchorTerm.model.ConflictPolicy
import com.yangyx.AnchorTerm.model.SessionViewMode
import com.yangyx.AnchorTerm.model.TerminalColorScheme
import com.yangyx.AnchorTerm.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "mobileterm_prefs")

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val defaultFontSizeSp: Float = 13f,
    val terminalThemeId: String = TerminalColorScheme.OBSIDIAN.id,
    val scrollbackLines: Int = 10_000,
    val showExtraKeys: Boolean = true,
    val wordWrapEnabled: Boolean = true,
    val confirmPaste: Boolean = false,
    val defaultTimeoutSec: Int = 15,
    val defaultKeepaliveSec: Int = 30,
    val appLockEnabled: Boolean = false,
    val appLockMode: AppLockMode = AppLockMode.ON_BACKGROUND,
    val appLockTimeoutSec: Int = 0,
    val flagSecure: Boolean = false,
    val clipboardClearSec: Int = 60,
    val foregroundServiceEnabled: Boolean = true,
    val notifyTransferDone: Boolean = true,
    val notifyDisconnect: Boolean = true,
    val defaultConflictPolicy: ConflictPolicy = ConflictPolicy.OVERWRITE,
    val sessionLoggingEnabled: Boolean = false,
    val showHiddenFiles: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val sessionViewMode: SessionViewMode = SessionViewMode.LIST,
    val activeKeywordSchemeId: String = KeywordSchemeStore.BUILTIN_COLORFUL_NETWORK_ID
)

class AppPreferences(private val context: Context) {

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[KEY_THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            language = prefs[KEY_LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.SYSTEM,
            defaultFontSizeSp = (prefs[KEY_FONT_SIZE] ?: 13f).coerceIn(5f, 24f),
            terminalThemeId = prefs[KEY_TERMINAL_THEME] ?: TerminalColorScheme.OBSIDIAN.id,
            scrollbackLines = (prefs[KEY_SCROLLBACK] ?: 10_000).coerceIn(1_000, 20_000),
            showExtraKeys = prefs[KEY_EXTRA_KEYS] ?: true,
            wordWrapEnabled = prefs[KEY_WORD_WRAP] ?: true,
            confirmPaste = prefs[KEY_CONFIRM_PASTE] ?: false,
            defaultTimeoutSec = (prefs[KEY_TIMEOUT] ?: 15).coerceIn(5, 120),
            defaultKeepaliveSec = (prefs[KEY_KEEPALIVE] ?: 30).coerceIn(5, 300),
            appLockEnabled = prefs[KEY_APP_LOCK] ?: false,
            appLockMode = prefs[KEY_LOCK_MODE]?.let { runCatching { AppLockMode.valueOf(it) }.getOrNull() }
                ?: AppLockMode.ON_BACKGROUND,
            appLockTimeoutSec = prefs[KEY_LOCK_TIMEOUT] ?: 0,
            flagSecure = prefs[KEY_FLAG_SECURE] ?: false,
            clipboardClearSec = prefs[KEY_CLIPBOARD_CLEAR] ?: 60,
            foregroundServiceEnabled = prefs[KEY_FGS_ENABLED] ?: true,
            notifyTransferDone = prefs[KEY_NOTIFY_TRANSFER] ?: true,
            notifyDisconnect = prefs[KEY_NOTIFY_DISCONNECT] ?: true,
            defaultConflictPolicy = prefs[KEY_CONFLICT_POLICY]?.let {
                runCatching { ConflictPolicy.valueOf(it) }.getOrNull()
            } ?: ConflictPolicy.OVERWRITE,
            sessionLoggingEnabled = prefs[KEY_SESSION_LOGGING] ?: false,
            showHiddenFiles = prefs[KEY_SHOW_HIDDEN] ?: false,
            onboardingCompleted = prefs[KEY_ONBOARDING] ?: false,
            sessionViewMode = prefs[KEY_SESSION_VIEW_MODE]?.let {
                runCatching { SessionViewMode.valueOf(it) }.getOrNull()
            } ?: SessionViewMode.LIST,
            activeKeywordSchemeId = prefs[KEY_KEYWORD_SCHEME_ID] ?: KeywordSchemeStore.BUILTIN_COLORFUL_NETWORK_ID
        )
    }

    suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { prefs ->
            val current = UserSettings(
                themeMode = prefs[KEY_THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.DARK,
                language = prefs[KEY_LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                    ?: AppLanguage.SYSTEM,
                defaultFontSizeSp = prefs[KEY_FONT_SIZE] ?: 13f,
                terminalThemeId = prefs[KEY_TERMINAL_THEME] ?: TerminalColorScheme.OBSIDIAN.id,
                scrollbackLines = prefs[KEY_SCROLLBACK] ?: 10_000,
                showExtraKeys = prefs[KEY_EXTRA_KEYS] ?: true,
                wordWrapEnabled = prefs[KEY_WORD_WRAP] ?: true,
                confirmPaste = prefs[KEY_CONFIRM_PASTE] ?: false,
                defaultTimeoutSec = prefs[KEY_TIMEOUT] ?: 15,
                defaultKeepaliveSec = prefs[KEY_KEEPALIVE] ?: 30,
                appLockEnabled = prefs[KEY_APP_LOCK] ?: false,
                appLockMode = prefs[KEY_LOCK_MODE]?.let { runCatching { AppLockMode.valueOf(it) }.getOrNull() }
                    ?: AppLockMode.ON_BACKGROUND,
                appLockTimeoutSec = prefs[KEY_LOCK_TIMEOUT] ?: 0,
                flagSecure = prefs[KEY_FLAG_SECURE] ?: false,
                clipboardClearSec = prefs[KEY_CLIPBOARD_CLEAR] ?: 60,
                foregroundServiceEnabled = prefs[KEY_FGS_ENABLED] ?: true,
                notifyTransferDone = prefs[KEY_NOTIFY_TRANSFER] ?: true,
                notifyDisconnect = prefs[KEY_NOTIFY_DISCONNECT] ?: true,
                defaultConflictPolicy = prefs[KEY_CONFLICT_POLICY]?.let {
                    runCatching { ConflictPolicy.valueOf(it) }.getOrNull()
                } ?: ConflictPolicy.OVERWRITE,
                sessionLoggingEnabled = prefs[KEY_SESSION_LOGGING] ?: false,
                showHiddenFiles = prefs[KEY_SHOW_HIDDEN] ?: false,
                onboardingCompleted = prefs[KEY_ONBOARDING] ?: false,
                sessionViewMode = prefs[KEY_SESSION_VIEW_MODE]?.let {
                    runCatching { SessionViewMode.valueOf(it) }.getOrNull()
                } ?: SessionViewMode.LIST,
                activeKeywordSchemeId = prefs[KEY_KEYWORD_SCHEME_ID] ?: KeywordSchemeStore.BUILTIN_COLORFUL_NETWORK_ID
            )
            val next = transform(current)
            prefs[KEY_THEME_MODE] = next.themeMode.name
            prefs[KEY_LANGUAGE] = next.language.name
            prefs[KEY_FONT_SIZE] = next.defaultFontSizeSp
            prefs[KEY_TERMINAL_THEME] = next.terminalThemeId
            prefs[KEY_SCROLLBACK] = next.scrollbackLines
            prefs[KEY_EXTRA_KEYS] = next.showExtraKeys
            prefs[KEY_WORD_WRAP] = next.wordWrapEnabled
            prefs[KEY_CONFIRM_PASTE] = next.confirmPaste
            prefs[KEY_TIMEOUT] = next.defaultTimeoutSec
            prefs[KEY_KEEPALIVE] = next.defaultKeepaliveSec
            prefs[KEY_APP_LOCK] = next.appLockEnabled
            prefs[KEY_LOCK_MODE] = next.appLockMode.name
            prefs[KEY_LOCK_TIMEOUT] = next.appLockTimeoutSec
            prefs[KEY_FLAG_SECURE] = next.flagSecure
            prefs[KEY_CLIPBOARD_CLEAR] = next.clipboardClearSec
            prefs[KEY_FGS_ENABLED] = next.foregroundServiceEnabled
            prefs[KEY_NOTIFY_TRANSFER] = next.notifyTransferDone
            prefs[KEY_NOTIFY_DISCONNECT] = next.notifyDisconnect
            prefs[KEY_CONFLICT_POLICY] = next.defaultConflictPolicy.name
            prefs[KEY_SESSION_LOGGING] = next.sessionLoggingEnabled
            prefs[KEY_SHOW_HIDDEN] = next.showHiddenFiles
            prefs[KEY_ONBOARDING] = next.onboardingCompleted
            prefs[KEY_SESSION_VIEW_MODE] = next.sessionViewMode.name
            prefs[KEY_KEYWORD_SCHEME_ID] = next.activeKeywordSchemeId
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_FONT_SIZE = floatPreferencesKey("font_size")
        private val KEY_TERMINAL_THEME = stringPreferencesKey("terminal_theme")
        private val KEY_SCROLLBACK = intPreferencesKey("scrollback_lines")
        private val KEY_EXTRA_KEYS = booleanPreferencesKey("show_extra_keys")
        private val KEY_WORD_WRAP = booleanPreferencesKey("word_wrap_enabled")
        private val KEY_CONFIRM_PASTE = booleanPreferencesKey("confirm_paste")
        private val KEY_TIMEOUT = intPreferencesKey("default_timeout_sec")
        private val KEY_KEEPALIVE = intPreferencesKey("default_keepalive_sec")
        private val KEY_APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        private val KEY_LOCK_MODE = stringPreferencesKey("app_lock_mode")
        private val KEY_LOCK_TIMEOUT = intPreferencesKey("app_lock_timeout_sec")
        private val KEY_FLAG_SECURE = booleanPreferencesKey("flag_secure")
        private val KEY_CLIPBOARD_CLEAR = intPreferencesKey("clipboard_clear_sec")
        private val KEY_FGS_ENABLED = booleanPreferencesKey("fgs_enabled")
        private val KEY_NOTIFY_TRANSFER = booleanPreferencesKey("notify_transfer_done")
        private val KEY_NOTIFY_DISCONNECT = booleanPreferencesKey("notify_disconnect")
        private val KEY_CONFLICT_POLICY = stringPreferencesKey("default_conflict_policy")
        private val KEY_SESSION_LOGGING = booleanPreferencesKey("session_logging_enabled")
        private val KEY_SHOW_HIDDEN = booleanPreferencesKey("show_hidden_files")
        private val KEY_ONBOARDING = booleanPreferencesKey("onboarding_completed")
        private val KEY_SESSION_VIEW_MODE = stringPreferencesKey("session_view_mode")
        private val KEY_KEYWORD_SCHEME_ID = stringPreferencesKey("active_keyword_scheme_id")
    }
}
