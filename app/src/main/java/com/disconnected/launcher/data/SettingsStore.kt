package com.disconnected.launcher.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** User choices that are not part of the unlock economy. Local only. */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _whitelist = MutableStateFlow(prefs.getStringSet(KEY_WHITELIST, emptySet())!!.toSet())
    val whitelist: StateFlow<Set<String>> = _whitelist.asStateFlow()

    private val _restricted = MutableStateFlow(prefs.getStringSet(KEY_RESTRICTED, emptySet())!!.toSet())
    val restricted: StateFlow<Set<String>> = _restricted.asStateFlow()

    private val _onboardingDone = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDING, false))
    val onboardingDone: StateFlow<Boolean> = _onboardingDone.asStateFlow()

    fun setWhitelisted(pkg: String, whitelisted: Boolean) {
        _whitelist.update { if (whitelisted) it + pkg else it - pkg }
        prefs.edit().putStringSet(KEY_WHITELIST, _whitelist.value).apply()
    }

    fun setRestricted(pkg: String, restricted: Boolean) {
        _restricted.update { if (restricted) it + pkg else it - pkg }
        prefs.edit().putStringSet(KEY_RESTRICTED, _restricted.value).apply()
    }

    fun setOnboardingDone() {
        _onboardingDone.value = true
        prefs.edit().putBoolean(KEY_ONBOARDING, true).apply()
    }

    private companion object {
        const val KEY_WHITELIST = "whitelist"
        const val KEY_RESTRICTED = "restricted"
        const val KEY_ONBOARDING = "onboarding_done"
    }
}
