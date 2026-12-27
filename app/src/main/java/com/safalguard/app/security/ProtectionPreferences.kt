package com.safalguard.app.security

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ProtectionConfig(
    val isProtectionEnabled: Boolean = true,
    val blockPowerMenu: Boolean = true,
    val blockQuickSettings: Boolean = true,
    val lowBatteryPingEnabled: Boolean = true,
    val intruderPhotoEnabled: Boolean = true,
    val saveIntruderToGallery: Boolean = false,
    val trustedContacts: List<String> = emptyList(),
    val locationKeyword: String = DEFAULT_LOCATION_KEYWORD,
    val sirenKeyword: String = DEFAULT_SIREN_KEYWORD,
    val lastCoordsText: String = "",
    val gracePeriodSeconds: Int = DEFAULT_GRACE_SECONDS
) {
    companion object {
        const val DEFAULT_GRACE_SECONDS = 15
        const val DEFAULT_LOCATION_KEYWORD = "LOC"
        const val DEFAULT_SIREN_KEYWORD = "RING"
    }
}

/**
 * Persists SafalGuard protection preferences and event-driven counters.
 * No custom PIN or password is ever stored; all authentication delegates to the device screen lock.
 */
class ProtectionPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<ProtectionConfig> = _config.asStateFlow()

    val current: ProtectionConfig
        get() = _config.value

    private fun loadConfig(): ProtectionConfig {
        val rawContacts = prefs.getString(KEY_TRUSTED_CONTACTS, "") ?: ""
        val contacts = rawContacts
            .split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        return ProtectionConfig(
            isProtectionEnabled = prefs.getBoolean(KEY_PROTECTION_ENABLED, true),
            blockPowerMenu = prefs.getBoolean(KEY_BLOCK_POWER_MENU, true),
            blockQuickSettings = prefs.getBoolean(KEY_BLOCK_QUICK_SETTINGS, true),
            lowBatteryPingEnabled = prefs.getBoolean(KEY_LOW_BATTERY_PING, true),
            intruderPhotoEnabled = prefs.getBoolean(KEY_INTRUDER_PHOTO, true),
            saveIntruderToGallery = prefs.getBoolean(KEY_SAVE_INTRUDER_GALLERY, false),
            trustedContacts = contacts,
            locationKeyword = prefs.getString(
                KEY_LOCATION_KEYWORD,
                ProtectionConfig.DEFAULT_LOCATION_KEYWORD
            ).orEmpty().ifBlank { ProtectionConfig.DEFAULT_LOCATION_KEYWORD },
            sirenKeyword = prefs.getString(
                KEY_SIREN_KEYWORD,
                ProtectionConfig.DEFAULT_SIREN_KEYWORD
            ).orEmpty().ifBlank { ProtectionConfig.DEFAULT_SIREN_KEYWORD },
            lastCoordsText = prefs.getString(KEY_LAST_COORDS_TEXT, "").orEmpty(),
            gracePeriodSeconds = prefs.getInt(
                KEY_GRACE_SECONDS,
                ProtectionConfig.DEFAULT_GRACE_SECONDS
            ).coerceIn(5, 60)
        )
    }

    fun setProtectionEnabled(enabled: Boolean) {
        if (_config.value.isProtectionEnabled == enabled) return
        prefs.edit().putBoolean(KEY_PROTECTION_ENABLED, enabled).apply()
        _config.value = _config.value.copy(isProtectionEnabled = enabled)
    }

    fun setBlockPowerMenu(enabled: Boolean) {
        if (_config.value.blockPowerMenu == enabled) return
        prefs.edit().putBoolean(KEY_BLOCK_POWER_MENU, enabled).apply()
        _config.value = _config.value.copy(blockPowerMenu = enabled)
    }

    fun setBlockQuickSettings(enabled: Boolean) {
        if (_config.value.blockQuickSettings == enabled) return
        prefs.edit().putBoolean(KEY_BLOCK_QUICK_SETTINGS, enabled).apply()
        _config.value = _config.value.copy(blockQuickSettings = enabled)
    }

    fun setLowBatteryPingEnabled(enabled: Boolean) {
        if (_config.value.lowBatteryPingEnabled == enabled) return
        prefs.edit().putBoolean(KEY_LOW_BATTERY_PING, enabled).apply()
        _config.value = _config.value.copy(lowBatteryPingEnabled = enabled)
    }

    fun setIntruderPhotoEnabled(enabled: Boolean) {
        if (_config.value.intruderPhotoEnabled == enabled) return
        prefs.edit().putBoolean(KEY_INTRUDER_PHOTO, enabled).apply()
        _config.value = _config.value.copy(intruderPhotoEnabled = enabled)
    }

    fun setSaveIntruderToGallery(enabled: Boolean) {
        if (_config.value.saveIntruderToGallery == enabled) return
        prefs.edit().putBoolean(KEY_SAVE_INTRUDER_GALLERY, enabled).apply()
        _config.value = _config.value.copy(saveIntruderToGallery = enabled)
    }

    fun addTrustedContact(number: String): Boolean {
        val cleaned = number.trim()
        if (cleaned.filter { it.isDigit() }.length < 6) return false
        val currentList = _config.value.trustedContacts.toMutableList()
        if (currentList.any { it.equals(cleaned, ignoreCase = true) }) return false
        currentList.add(cleaned)
        saveContacts(currentList)
        return true
    }

    fun removeTrustedContact(number: String) {
        val updated = _config.value.trustedContacts.filterNot { it == number }
        saveContacts(updated)
    }

    private fun saveContacts(contacts: List<String>) {
        prefs.edit().putString(KEY_TRUSTED_CONTACTS, contacts.joinToString("|")).apply()
        _config.value = _config.value.copy(trustedContacts = contacts)
    }

    fun setLocationKeyword(keyword: String) {
        val clean = keyword.trim().take(24)
        if (clean.isEmpty()) return
        prefs.edit().putString(KEY_LOCATION_KEYWORD, clean).apply()
        _config.value = _config.value.copy(locationKeyword = clean)
    }

    fun setSirenKeyword(keyword: String) {
        val clean = keyword.trim().take(24)
        if (clean.isEmpty()) return
        prefs.edit().putString(KEY_SIREN_KEYWORD, clean).apply()
        _config.value = _config.value.copy(sirenKeyword = clean)
    }

    fun setLastCoordsText(summary: String) {
        prefs.edit().putString(KEY_LAST_COORDS_TEXT, summary).apply()
        _config.value = _config.value.copy(lastCoordsText = summary)
    }

    fun incrementFailedUnlockCount(): Int {
        val next = prefs.getInt(KEY_FAILED_UNLOCK_COUNT, 0) + 1
        prefs.edit().putInt(KEY_FAILED_UNLOCK_COUNT, next).apply()
        return next
    }

    fun resetFailedUnlockCount() {
        if (prefs.getInt(KEY_FAILED_UNLOCK_COUNT, 0) != 0) {
            prefs.edit().putInt(KEY_FAILED_UNLOCK_COUNT, 0).apply()
        }
    }

    var lowBatteryPingSentThisCycle: Boolean
        get() = prefs.getBoolean(KEY_BATTERY_PING_SENT, false)
        set(value) {
            prefs.edit().putBoolean(KEY_BATTERY_PING_SENT, value).apply()
        }

    private companion object {
        const val PREFS_NAME = "safalguard_prefs"
        const val KEY_PROTECTION_ENABLED = "protection_enabled"
        const val KEY_BLOCK_POWER_MENU = "block_power_menu"
        const val KEY_BLOCK_QUICK_SETTINGS = "block_quick_settings"
        const val KEY_LOW_BATTERY_PING = "low_battery_ping"
        const val KEY_INTRUDER_PHOTO = "intruder_photo"
        const val KEY_SAVE_INTRUDER_GALLERY = "save_intruder_gallery"
        const val KEY_TRUSTED_CONTACTS = "trusted_contacts"
        const val KEY_LOCATION_KEYWORD = "location_keyword"
        const val KEY_SIREN_KEYWORD = "siren_keyword"
        const val KEY_LAST_COORDS_TEXT = "last_coords_text"
        const val KEY_GRACE_SECONDS = "grace_seconds"
        const val KEY_FAILED_UNLOCK_COUNT = "failed_unlock_count"
        const val KEY_BATTERY_PING_SENT = "battery_ping_sent_cycle"
    }
}
