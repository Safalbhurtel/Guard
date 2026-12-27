package com.safalguard.app.security

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.safalguard.app.SafalGuardApp
import com.safalguard.app.service.SafalGuardAccessibilityService

/**
 * Internal non-exported ContentProvider bridging state between the :ui process (MainActivity)
 * and the lean background guard process (AccessibilityService, Receivers, TaskService).
 */
class SafalGuardStateProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val app = SafalGuardApp.instance
        val prefs = app.preferences
        val result = Bundle()

        when (method) {
            METHOD_GET_STATE -> {
                SafalGuardAccessibilityService.ensureForegroundShield()
                putConfigIntoBundle(result, prefs.current)
                result.putBoolean(KEY_SERVICE_CONNECTED, SafalGuardAccessibilityService.isServiceConnected)
            }

            METHOD_SET_PROTECTION -> {
                SafalGuardAccessibilityService.ensureForegroundShield()
                prefs.setProtectionEnabled(extras?.getBoolean(KEY_BOOL, true) ?: true)
                putConfigIntoBundle(result, prefs.current)
            }

            METHOD_SET_BLOCK_POWER -> {
                prefs.setBlockPowerMenu(extras?.getBoolean(KEY_BOOL, true) ?: true)
                putConfigIntoBundle(result, prefs.current)
            }

            METHOD_SET_BLOCK_QS -> {
                prefs.setBlockQuickSettings(extras?.getBoolean(KEY_BOOL, true) ?: true)
                putConfigIntoBundle(result, prefs.current)
            }

            METHOD_SET_LOW_BATTERY -> {
                prefs.setLowBatteryPingEnabled(extras?.getBoolean(KEY_BOOL, true) ?: true)
                putConfigIntoBundle(result, prefs.current)
            }

            METHOD_SET_INTRUDER_PHOTO -> {
                prefs.setIntruderPhotoEnabled(extras?.getBoolean(KEY_BOOL, true) ?: true)
                putConfigIntoBundle(result, prefs.current)
            }

            METHOD_SET_SAVE_GALLERY -> {
                prefs.setSaveIntruderToGallery(extras?.getBoolean(KEY_BOOL, false) ?: false)
                putConfigIntoBundle(result, prefs.current)
            }

            METHOD_ADD_CONTACT -> {
                val added = prefs.addTrustedContact(arg.orEmpty())
                result.putBoolean(KEY_BOOL, added)
                putConfigIntoBundle(result, prefs.current)
            }

            METHOD_REMOVE_CONTACT -> {
                prefs.removeTrustedContact(arg.orEmpty())
                putConfigIntoBundle(result, prefs.current)
            }

            METHOD_SET_KEYWORDS -> {
                val loc = extras?.getString(KEY_LOC_KEYWORD).orEmpty()
                val siren = extras?.getString(KEY_SIREN_KEYWORD).orEmpty()
                prefs.setLocationKeyword(loc)
                prefs.setSirenKeyword(siren)
                putConfigIntoBundle(result, prefs.current)
            }

            METHOD_SET_LAST_COORDS -> {
                prefs.setLastCoordsText(arg.orEmpty())
                putConfigIntoBundle(result, prefs.current)
            }
        }
        return result
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        private const val AUTHORITY_SUFFIX = ".state"
        private const val METHOD_GET_STATE = "get_state"
        private const val METHOD_SET_PROTECTION = "set_protection"
        private const val METHOD_SET_BLOCK_POWER = "set_block_power"
        private const val METHOD_SET_BLOCK_QS = "set_block_qs"
        private const val METHOD_SET_LOW_BATTERY = "set_low_battery"
        private const val METHOD_SET_INTRUDER_PHOTO = "set_intruder_photo"
        private const val METHOD_SET_SAVE_GALLERY = "set_save_gallery"
        private const val METHOD_ADD_CONTACT = "add_contact"
        private const val METHOD_REMOVE_CONTACT = "remove_contact"
        private const val METHOD_SET_KEYWORDS = "set_keywords"
        private const val METHOD_SET_LAST_COORDS = "set_last_coords"

        private const val KEY_BOOL = "bool"
        private const val KEY_SERVICE_CONNECTED = "service_connected"
        private const val KEY_PROTECTION = "protection"
        private const val KEY_POWER = "power"
        private const val KEY_QS = "qs"
        private const val KEY_LOW_BAT = "low_bat"
        private const val KEY_INTRUDER = "intruder"
        private const val KEY_SAVE_GALLERY = "save_gallery"
        private const val KEY_CONTACTS = "contacts"
        private const val KEY_LOC_KEYWORD = "loc_kw"
        private const val KEY_SIREN_KEYWORD = "siren_kw"
        private const val KEY_LAST_COORDS = "last_coords"

        private fun authorityUri(context: Context): Uri {
            return Uri.parse("content://${context.packageName}$AUTHORITY_SUFFIX")
        }

        private fun putConfigIntoBundle(bundle: Bundle, cfg: ProtectionConfig) {
            bundle.putBoolean(KEY_PROTECTION, cfg.isProtectionEnabled)
            bundle.putBoolean(KEY_POWER, cfg.blockPowerMenu)
            bundle.putBoolean(KEY_QS, cfg.blockQuickSettings)
            bundle.putBoolean(KEY_LOW_BAT, cfg.lowBatteryPingEnabled)
            bundle.putBoolean(KEY_INTRUDER, cfg.intruderPhotoEnabled)
            bundle.putBoolean(KEY_SAVE_GALLERY, cfg.saveIntruderToGallery)
            bundle.putStringArrayList(KEY_CONTACTS, ArrayList(cfg.trustedContacts))
            bundle.putString(KEY_LOC_KEYWORD, cfg.locationKeyword)
            bundle.putString(KEY_SIREN_KEYWORD, cfg.sirenKeyword)
            bundle.putString(KEY_LAST_COORDS, cfg.lastCoordsText)
        }

        private fun bundleToConfig(bundle: Bundle): ProtectionConfig {
            return ProtectionConfig(
                isProtectionEnabled = bundle.getBoolean(KEY_PROTECTION, true),
                blockPowerMenu = bundle.getBoolean(KEY_POWER, true),
                blockQuickSettings = bundle.getBoolean(KEY_QS, true),
                lowBatteryPingEnabled = bundle.getBoolean(KEY_LOW_BAT, true),
                intruderPhotoEnabled = bundle.getBoolean(KEY_INTRUDER, true),
                saveIntruderToGallery = bundle.getBoolean(KEY_SAVE_GALLERY, false),
                trustedContacts = bundle.getStringArrayList(KEY_CONTACTS)?.toList().orEmpty(),
                locationKeyword = bundle.getString(KEY_LOC_KEYWORD, ProtectionConfig.DEFAULT_LOCATION_KEYWORD),
                sirenKeyword = bundle.getString(KEY_SIREN_KEYWORD, ProtectionConfig.DEFAULT_SIREN_KEYWORD),
                lastCoordsText = bundle.getString(KEY_LAST_COORDS, "")
            )
        }

        fun fetchState(context: Context): Pair<ProtectionConfig, Boolean>? {
            val res = runCatching {
                context.contentResolver.call(authorityUri(context), METHOD_GET_STATE, null, null)
            }.getOrNull() ?: return null
            return bundleToConfig(res) to res.getBoolean(KEY_SERVICE_CONNECTED, false)
        }

        fun setProtection(context: Context, enabled: Boolean): ProtectionConfig? {
            val args = Bundle().apply { putBoolean(KEY_BOOL, enabled) }
            return callConfig(context, METHOD_SET_PROTECTION, null, args)
        }

        fun setBlockPower(context: Context, enabled: Boolean): ProtectionConfig? {
            val args = Bundle().apply { putBoolean(KEY_BOOL, enabled) }
            return callConfig(context, METHOD_SET_BLOCK_POWER, null, args)
        }

        fun setBlockQuickSettings(context: Context, enabled: Boolean): ProtectionConfig? {
            val args = Bundle().apply { putBoolean(KEY_BOOL, enabled) }
            return callConfig(context, METHOD_SET_BLOCK_QS, null, args)
        }

        fun setLowBatteryPing(context: Context, enabled: Boolean): ProtectionConfig? {
            val args = Bundle().apply { putBoolean(KEY_BOOL, enabled) }
            return callConfig(context, METHOD_SET_LOW_BATTERY, null, args)
        }

        fun setIntruderPhoto(context: Context, enabled: Boolean): ProtectionConfig? {
            val args = Bundle().apply { putBoolean(KEY_BOOL, enabled) }
            return callConfig(context, METHOD_SET_INTRUDER_PHOTO, null, args)
        }

        fun setSaveGallery(context: Context, enabled: Boolean): ProtectionConfig? {
            val args = Bundle().apply { putBoolean(KEY_BOOL, enabled) }
            return callConfig(context, METHOD_SET_SAVE_GALLERY, null, args)
        }

        fun addTrustedContact(context: Context, number: String): Pair<Boolean, ProtectionConfig?> {
            val res = runCatching {
                context.contentResolver.call(authorityUri(context), METHOD_ADD_CONTACT, number, null)
            }.getOrNull() ?: return false to null
            return res.getBoolean(KEY_BOOL, false) to bundleToConfig(res)
        }

        fun removeTrustedContact(context: Context, number: String): ProtectionConfig? {
            return callConfig(context, METHOD_REMOVE_CONTACT, number, null)
        }

        fun setKeywords(context: Context, loc: String, siren: String): ProtectionConfig? {
            val args = Bundle().apply {
                putString(KEY_LOC_KEYWORD, loc)
                putString(KEY_SIREN_KEYWORD, siren)
            }
            return callConfig(context, METHOD_SET_KEYWORDS, null, args)
        }

        fun setLastCoords(context: Context, coords: String): ProtectionConfig? {
            return callConfig(context, METHOD_SET_LAST_COORDS, coords, null)
        }

        private fun callConfig(
            context: Context,
            method: String,
            arg: String?,
            args: Bundle?
        ): ProtectionConfig? {
            val res = runCatching {
                context.contentResolver.call(authorityUri(context), method, arg, args)
            }.getOrNull() ?: return null
            return bundleToConfig(res)
        }
    }
}
