package com.safalguard.app.service

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

enum class BlockedSurface {
    NONE,
    POWER_MENU,
    QUICK_SETTINGS
}

enum class ConnectivityToggle {
    WIFI,
    HOTSPOT,
    MOBILE_DATA,
    AIRPLANE_MODE,
    LOCATION,
    BLUETOOTH
}

data class NodeSnapshot(
    val packageName: String?,
    val className: String?,
    val viewIdResourceName: String?,
    val text: String?,
    val contentDescription: String?,
    val isClickable: Boolean,
    val isCheckable: Boolean,
    val isVisibleToUser: Boolean,
    val boundsWidth: Int,
    val boundsHeight: Int,
    val children: List<NodeSnapshot> = emptyList()
)

/**
 * Pure Kotlin analyzer for Accessibility node trees across AOSP/Pixel, Samsung One UI,
 * and Xiaomi MIUI/HyperOS. Separated from Android AccessibilityNodeInfo for deterministic unit testing.
 */
object UiNodeInspector {

    private val SYSTEM_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.samsung.android.globalactions",
        "com.samsung.android.systemui",
        "miui.systemui.plugin",
        "com.miui.securitycenter",
        "com.oplus.globalactions",
        "com.oplus.systemui",
        "com.coloros.globalactions",
        "com.vivo.globalactions"
    )

    private val NOTIFICATION_SUBTREE_IDS = listOf(
        "notification_stack_scroller",
        "expandable_notification_row",
        "notification_guts",
        "status_bar_latest_event_content",
        "keyguard_message_area",
        "status_bar_container",
        "system_icons",
        "operator_name",
        "carrier_text"
    )

    private val POWER_MENU_ID_OR_CLASS_MARKERS = listOf(
        "globalactions",
        "global_actions",
        "sec_global_actions",
        "power_off_dialog",
        "shutdown_dialog",
        "reboot_dialog",
        "miui_global_action"
    )

    private val POWER_ACTION_LABELS = listOf(
        "power off",
        "shut down",
        "shutdown",
        "restart",
        "reboot",
        "slide to power off",
        "slide up to power off",
        "tap to power off",
        "hold to power off",
        "tap to shut down",
        "slide to shut down"
    )

    private val QS_CONTAINER_MARKERS = listOf(
        "quick_settings_panel",
        "quick_qs_panel",
        "qqs_tile_layout",
        "qqs_header",
        "qs_panel",
        "qs_header",
        "qs_footer",
        "qs_detail",
        "qs_customize",
        "qs_tile_layout",
        "expanded_qs",
        "tile_page",
        "sec_qs",
        "quick_panel",
        "control_center",
        "miui_control_center",
        "miui_qs",
        "internet_dialog",
        "bluetooth_tile_dialog",
        "brightness_slider",
        "qs_brightness"
    )

    private val QS_TILE_MARKERS = listOf(
        "qs_tile",
        "qstile",
        "tile_label",
        "qs_switch",
        "switch_widget"
    )

    fun isRelevantPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val pkg = packageName.lowercase()
        return pkg in SYSTEM_PACKAGES ||
            pkg.contains("systemui") ||
            pkg.contains("globalactions")
    }

    fun inspect(
        windowPackage: String?,
        windowClass: String?,
        root: NodeSnapshot?,
        blockPowerMenu: Boolean,
        blockQuickSettings: Boolean
    ): BlockedSurface {
        if (!blockPowerMenu && !blockQuickSettings) return BlockedSurface.NONE

        val pkg = (windowPackage ?: root?.packageName)?.lowercase()
        if (!isRelevantPackage(pkg)) return BlockedSurface.NONE

        val winCls = windowClass?.lowercase().orEmpty()
        if (blockPowerMenu && POWER_MENU_ID_OR_CLASS_MARKERS.any { winCls.contains(it) }) {
            return BlockedSurface.POWER_MENU
        }

        if (root == null) return BlockedSurface.NONE

        var hasPowerMenuStructure = false
        var hasPowerActionButton = false
        var hasEmergencyOrLockdown = false
        var hasVisibleQsContainer = false
        val detectedToggles = mutableSetOf<ConnectivityToggle>()
        var hasTileOrDialogContext = winCls.contains("dialog") || winCls.contains("panel")

        fun visit(node: NodeSnapshot, insideTileContext: Boolean) {
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            if (NOTIFICATION_SUBTREE_IDS.any { viewId.contains(it) }) {
                return
            }

            val cls = node.className?.lowercase().orEmpty()
            val nodeVisible = node.isVisibleToUser && node.boundsWidth > 0 && node.boundsHeight > 0

            if (nodeVisible && blockPowerMenu) {
                if (POWER_MENU_ID_OR_CLASS_MARKERS.any { viewId.contains(it) || cls.contains(it) }) {
                    hasPowerMenuStructure = true
                }
            }

            if (nodeVisible && blockQuickSettings) {
                if (node.boundsHeight >= 40 && node.boundsWidth >= 40 &&
                    QS_CONTAINER_MARKERS.any { viewId.contains(it) || cls.contains(it) }
                ) {
                    hasVisibleQsContainer = true
                }
            }

            val isTileNode = insideTileContext ||
                QS_TILE_MARKERS.any { viewId.contains(it) || cls.contains(it) } ||
                cls.endsWith(".switch") ||
                cls.contains("toggle") ||
                cls.contains("qstile")

            if (isTileNode) {
                hasTileOrDialogContext = true
            }

            if (nodeVisible) {
                val combinedLabels = listOfNotNull(node.text, node.contentDescription)
                    .map { normalizeLabel(it) }
                    .filter { it.isNotEmpty() }

                for (label in combinedLabels) {
                    if (blockPowerMenu && matchesPowerAction(label)) {
                        hasPowerActionButton = true
                    }
                    if (blockPowerMenu && (label == "emergency" || label == "emergency call" || label == "lockdown")) {
                        hasEmergencyOrLockdown = true
                    }

                    if (blockQuickSettings) {
                        matchConnectivityToggle(label)?.let { detectedToggles.add(it) }
                    }
                }
            }

            val childTileContext = isTileNode || (node.isClickable && nodeVisible)
            for (child in node.children) {
                visit(child, childTileContext)
            }
        }

        visit(root, insideTileContext = false)

        if (blockPowerMenu && (hasPowerMenuStructure || hasPowerActionButton)) {
            return BlockedSurface.POWER_MENU
        }

        if (blockQuickSettings) {
            if (detectedToggles.size >= 2) {
                return BlockedSurface.QUICK_SETTINGS
            }
            if (hasVisibleQsContainer && (detectedToggles.isNotEmpty() || hasTileOrDialogContext)) {
                return BlockedSurface.QUICK_SETTINGS
            }
        }

        return BlockedSurface.NONE
    }

    /**
     * Zero-allocation live AccessibilityNodeInfo inspection used on-device.
     * Reuses a single Rect and avoids allocating intermediate NodeSnapshot objects.
     */
    fun inspectLive(
        windowPackage: String?,
        windowClass: String?,
        root: AccessibilityNodeInfo?,
        scratchRect: Rect,
        blockPowerMenu: Boolean,
        blockQuickSettings: Boolean
    ): BlockedSurface {
        if (!blockPowerMenu && !blockQuickSettings) return BlockedSurface.NONE

        val pkg = (windowPackage ?: root?.packageName?.toString())?.lowercase()
        if (!isRelevantPackage(pkg)) return BlockedSurface.NONE

        val winCls = windowClass?.lowercase().orEmpty()
        if (blockPowerMenu && POWER_MENU_ID_OR_CLASS_MARKERS.any { winCls.contains(it) }) {
            return BlockedSurface.POWER_MENU
        }

        if (root == null) return BlockedSurface.NONE

        var hasPowerMenuStructure = false
        var hasPowerActionButton = false
        var hasVisibleQsContainer = false
        val detectedToggles = mutableSetOf<ConnectivityToggle>()
        var hasTileOrDialogContext = winCls.contains("dialog") || winCls.contains("panel")
        var visitedNodes = 0

        fun visit(node: AccessibilityNodeInfo, depth: Int, insideTileContext: Boolean) {
            if (visitedNodes >= MAX_LIVE_NODES || depth > MAX_LIVE_DEPTH) return
            visitedNodes++

            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            if (NOTIFICATION_SUBTREE_IDS.any { viewId.contains(it) }) {
                return
            }

            val cls = node.className?.toString()?.lowercase().orEmpty()
            node.getBoundsInScreen(scratchRect)
            val width = scratchRect.width()
            val height = scratchRect.height()
            val nodeVisible = node.isVisibleToUser && width > 0 && height > 0

            if (nodeVisible && blockPowerMenu) {
                if (POWER_MENU_ID_OR_CLASS_MARKERS.any { viewId.contains(it) || cls.contains(it) }) {
                    hasPowerMenuStructure = true
                }
            }

            if (nodeVisible && blockQuickSettings) {
                if (height >= 40 && width >= 40 &&
                    QS_CONTAINER_MARKERS.any { viewId.contains(it) || cls.contains(it) }
                ) {
                    hasVisibleQsContainer = true
                }
            }

            val isTileNode = insideTileContext ||
                QS_TILE_MARKERS.any { viewId.contains(it) || cls.contains(it) } ||
                cls.endsWith(".switch") ||
                cls.contains("toggle") ||
                cls.contains("qstile")

            if (isTileNode) {
                hasTileOrDialogContext = true
            }

            if (nodeVisible) {
                val rawText = node.text?.toString()
                val rawDesc = node.contentDescription?.toString()
                checkNodeLabel(
                    rawLabel = rawText,
                    nodeClickable = node.isClickable,
                    nodeCheckable = node.isCheckable,
                    insideTileContext = insideTileContext,
                    isTileNode = isTileNode,
                    hasPowerMenuStructure = hasPowerMenuStructure,
                    viewId = viewId,
                    cls = cls,
                    blockPowerMenu = blockPowerMenu,
                    blockQuickSettings = blockQuickSettings,
                    onPowerAction = { hasPowerActionButton = true },
                    onToggle = { detectedToggles.add(it) }
                )
                if (rawDesc != null && rawDesc != rawText) {
                    checkNodeLabel(
                        rawLabel = rawDesc,
                        nodeClickable = node.isClickable,
                        nodeCheckable = node.isCheckable,
                        insideTileContext = insideTileContext,
                        isTileNode = isTileNode,
                        hasPowerMenuStructure = hasPowerMenuStructure,
                        viewId = viewId,
                        cls = cls,
                        blockPowerMenu = blockPowerMenu,
                        blockQuickSettings = blockQuickSettings,
                        onPowerAction = { hasPowerActionButton = true },
                        onToggle = { detectedToggles.add(it) }
                    )
                }
            }

            if (depth < MAX_LIVE_DEPTH && visitedNodes < MAX_LIVE_NODES) {
                val childTileContext = isTileNode || (node.isClickable && nodeVisible)
                val count = node.childCount
                for (i in 0 until count) {
                    if (visitedNodes >= MAX_LIVE_NODES) break
                    val child = node.getChild(i) ?: continue
                    try {
                        visit(child, depth + 1, childTileContext)
                    } finally {
                        @Suppress("DEPRECATION")
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            child.recycle()
                        }
                    }
                }
            }
        }

        visit(root, depth = 0, insideTileContext = false)

        if (blockPowerMenu && (hasPowerMenuStructure || hasPowerActionButton)) {
            return BlockedSurface.POWER_MENU
        }
        if (blockQuickSettings) {
            if (detectedToggles.size >= 2) {
                return BlockedSurface.QUICK_SETTINGS
            }
            if (hasVisibleQsContainer && (detectedToggles.isNotEmpty() || hasTileOrDialogContext)) {
                return BlockedSurface.QUICK_SETTINGS
            }
        }
        return BlockedSurface.NONE
    }

    private inline fun checkNodeLabel(
        rawLabel: String?,
        nodeClickable: Boolean,
        nodeCheckable: Boolean,
        insideTileContext: Boolean,
        isTileNode: Boolean,
        hasPowerMenuStructure: Boolean,
        viewId: String,
        cls: String,
        blockPowerMenu: Boolean,
        blockQuickSettings: Boolean,
        onPowerAction: () -> Unit,
        onToggle: (ConnectivityToggle) -> Unit
    ) {
        if (rawLabel.isNullOrBlank()) return
        val label = normalizeLabel(rawLabel)
        if (label.isEmpty()) return

        if (blockPowerMenu && matchesPowerAction(label)) {
            onPowerAction()
        }
        if (blockQuickSettings) {
            matchConnectivityToggle(label)?.let(onToggle)
        }
    }

    private const val MAX_LIVE_DEPTH = 14
    private const val MAX_LIVE_NODES = 240

    internal fun matchConnectivityToggle(rawLabel: String): ConnectivityToggle? {
        val label = normalizeLabel(rawLabel)
        if (label.isEmpty() || label.length > 64) return null
        if (label.contains("wi-fi calling") || label.contains("wifi calling")) return null

        return when {
            matchesKeyword(label, "wi-fi hotspot", "mobile hotspot", "personal hotspot", "hotspot", "tethering") ->
                ConnectivityToggle.HOTSPOT
            matchesKeyword(label, "airplane mode", "flight mode", "aeroplane mode") ->
                ConnectivityToggle.AIRPLANE_MODE
            matchesKeyword(label, "mobile data", "cellular data", "sim data", "5g data", "4g data") ->
                ConnectivityToggle.MOBILE_DATA
            matchesKeyword(label, "wi-fi", "wifi", "wlan", "internet") ->
                ConnectivityToggle.WIFI
            matchesKeyword(label, "location", "gps") ->
                ConnectivityToggle.LOCATION
            matchesKeyword(label, "bluetooth") ->
                ConnectivityToggle.BLUETOOTH
            else -> null
        }
    }

    private fun normalizeLabel(raw: String): String {
        return raw.trim().lowercase().replace(Regex("\\s+"), " ")
    }

    private fun matchesPowerAction(label: String): Boolean {
        if (label.length > 32) return false
        return POWER_ACTION_LABELS.any { action ->
            label == action || label.startsWith("$action,") || label.startsWith("$action:")
        }
    }

    private fun matchesKeyword(label: String, vararg keywords: String): Boolean {
        for (kw in keywords) {
            if (label == kw ||
                label.startsWith("$kw,") ||
                label.startsWith("$kw:") ||
                label.startsWith("$kw ") ||
                label.endsWith(" $kw") ||
                label.contains(", $kw")
            ) {
                return true
            }
        }
        return false
    }
}
