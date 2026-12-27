package com.safalguard.app.service

import org.junit.Assert.assertEquals
import org.junit.Test

class UiNodeInspectorTest {

    private fun node(
        pkg: String = "com.android.systemui",
        cls: String = "android.widget.FrameLayout",
        id: String? = null,
        text: String? = null,
        desc: String? = null,
        clickable: Boolean = false,
        checkable: Boolean = false,
        visible: Boolean = true,
        w: Int = 200,
        h: Int = 100,
        children: List<NodeSnapshot> = emptyList()
    ) = NodeSnapshot(
        packageName = pkg,
        className = cls,
        viewIdResourceName = id,
        text = text,
        contentDescription = desc,
        isClickable = clickable,
        isCheckable = checkable,
        isVisibleToUser = visible,
        boundsWidth = w,
        boundsHeight = h,
        children = children
    )

    @Test
    fun `detects Pixel AOSP power menu via GlobalActions class`() {
        val root = node(
            pkg = "com.android.systemui",
            cls = "com.android.systemui.globalactions.GlobalActionsDialogLite",
            children = listOf(
                node(text = "Power off", clickable = true, cls = "android.widget.Button"),
                node(text = "Restart", clickable = true, cls = "android.widget.Button")
            )
        )
        val result = UiNodeInspector.inspect(
            windowPackage = "com.android.systemui",
            windowClass = "com.android.systemui.globalactions.GlobalActionsDialogLite",
            root = root,
            blockPowerMenu = true,
            blockQuickSettings = true
        )
        assertEquals(BlockedSurface.POWER_MENU, result)
    }

    @Test
    fun `detects Samsung and Xiaomi power menu via power action labels`() {
        val root = node(
            pkg = "com.samsung.android.globalactions",
            children = listOf(
                node(text = "Power off", clickable = true),
                node(text = "Restart", clickable = true),
                node(text = "Emergency mode", clickable = true)
            )
        )
        val result = UiNodeInspector.inspect(
            windowPackage = "com.samsung.android.globalactions",
            windowClass = "android.widget.FrameLayout",
            root = root,
            blockPowerMenu = true,
            blockQuickSettings = true
        )
        assertEquals(BlockedSurface.POWER_MENU, result)
    }

    @Test
    fun `detects Quick Settings panel on lock screen with connectivity toggles`() {
        val root = node(
            pkg = "com.android.systemui",
            id = "com.android.systemui:id/quick_settings_panel",
            children = listOf(
                node(id = "com.android.systemui:id/qs_tile", desc = "Wi-Fi, Connected", clickable = true),
                node(id = "com.android.systemui:id/qs_tile", desc = "Bluetooth, On", clickable = true),
                node(id = "com.android.systemui:id/qs_tile", desc = "Airplane mode, Off", clickable = true),
                node(id = "com.android.systemui:id/qs_tile", desc = "Hotspot, Off", clickable = true),
                node(id = "com.android.systemui:id/qs_tile", desc = "Location, On", clickable = true),
                node(id = "com.android.systemui:id/qs_tile", desc = "Mobile data, On", clickable = true)
            )
        )
        val result = UiNodeInspector.inspect(
            windowPackage = "com.android.systemui",
            windowClass = "android.widget.FrameLayout",
            root = root,
            blockPowerMenu = true,
            blockQuickSettings = true
        )
        assertEquals(BlockedSurface.QUICK_SETTINGS, result)
    }

    @Test
    fun `detects Xiaomi Control Center with WLAN and Flight mode`() {
        val root = node(
            pkg = "miui.systemui.plugin",
            id = "miui.systemui.plugin:id/miui_control_center",
            children = listOf(
                node(text = "WLAN", clickable = true),
                node(text = "Mobile data", clickable = true),
                node(text = "Flight mode", clickable = true)
            )
        )
        val result = UiNodeInspector.inspect(
            windowPackage = "miui.systemui.plugin",
            windowClass = "android.widget.FrameLayout",
            root = root,
            blockPowerMenu = true,
            blockQuickSettings = true
        )
        assertEquals(BlockedSurface.QUICK_SETTINGS, result)
    }

    @Test
    fun `ignores normal lock screen with clock and notifications mentioning wifi or restart`() {
        val root = node(
            pkg = "com.android.systemui",
            id = "com.android.systemui:id/keyguard_root_view",
            children = listOf(
                node(id = "com.android.systemui:id/clock_view", text = "12:42"),
                node(
                    id = "com.android.systemui:id/notification_stack_scroller",
                    children = listOf(
                        node(text = "Please restart router to fix Wi-Fi and Bluetooth", clickable = true)
                    )
                ),
                // Hidden collapsed QS frame should be ignored when not visible
                node(
                    id = "com.android.systemui:id/quick_settings_panel",
                    visible = false,
                    children = listOf(
                        node(desc = "Wi-Fi", clickable = true, visible = false),
                        node(desc = "Bluetooth", clickable = true, visible = false)
                    )
                )
            )
        )
        val result = UiNodeInspector.inspect(
            windowPackage = "com.android.systemui",
            windowClass = "com.android.systemui.shade.NotificationShadeWindowView",
            root = root,
            blockPowerMenu = true,
            blockQuickSettings = true
        )
        assertEquals(BlockedSurface.NONE, result)
    }

    @Test
    fun `respects disabled block flags`() {
        val root = node(
            pkg = "com.android.systemui",
            cls = "com.android.systemui.globalactions.GlobalActionsDialogLite"
        )
        val result = UiNodeInspector.inspect(
            windowPackage = "com.android.systemui",
            windowClass = "com.android.systemui.globalactions.GlobalActionsDialogLite",
            root = root,
            blockPowerMenu = false,
            blockQuickSettings = true
        )
        assertEquals(BlockedSurface.NONE, result)
    }

    @Test
    fun `detects Samsung multiline Quick Settings labels and compact 1-row QQS`() {
        val multilineRoot = node(
            pkg = "com.android.systemui",
            id = "com.android.systemui:id/sec_qs_panel",
            children = listOf(
                node(text = "Mobile\ndata", clickable = true),
                node(text = "Airplane\nmode", clickable = true)
            )
        )
        assertEquals(
            BlockedSurface.QUICK_SETTINGS,
            UiNodeInspector.inspect("com.android.systemui", null, multilineRoot, true, true)
        )

        val compactQqsRoot = node(
            pkg = "com.android.systemui",
            id = "com.android.systemui:id/quick_qs_panel",
            children = listOf(
                node(id = "com.android.systemui:id/qs_tile", desc = "Wi-Fi, Off", clickable = true)
            )
        )
        assertEquals(
            BlockedSurface.QUICK_SETTINGS,
            UiNodeInspector.inspect("com.android.systemui", null, compactQqsRoot, true, true)
        )
    }

    @Test
    fun `does not false-trigger on Wi-Fi calling carrier label or unclickable restart banner`() {
        val lockscreenRoot = node(
            pkg = "com.android.systemui",
            id = "com.android.systemui:id/keyguard_root_view",
            children = listOf(
                node(text = "Carrier Wi-Fi calling", clickable = true),
                node(text = "Wi-Fi calling", clickable = true),
                node(
                    cls = "android.widget.TextView",
                    text = "Restart required to finish security update",
                    clickable = false
                )
            )
        )
        assertEquals(
            BlockedSurface.NONE,
            UiNodeInspector.inspect(
                windowPackage = "com.android.systemui",
                windowClass = "com.android.systemui.shade.NotificationShadeWindowView",
                root = lockscreenRoot,
                blockPowerMenu = true,
                blockQuickSettings = true
            )
        )
    }

    @Test
    fun `detects sibling non-clickable Quick Settings tile labels and drag-slider Power Menu`() {
        val siblingQsRoot = node(
            pkg = "com.android.systemui",
            id = "com.android.systemui:id/control_center",
            children = listOf(
                node(
                    clickable = false,
                    children = listOf(
                        node(cls = "android.widget.ImageView", clickable = true),
                        node(cls = "android.widget.TextView", text = "Wi-Fi", clickable = false)
                    )
                ),
                node(
                    clickable = false,
                    children = listOf(
                        node(cls = "android.widget.ImageView", clickable = true),
                        node(cls = "android.widget.TextView", text = "Bluetooth", clickable = false)
                    )
                )
            )
        )
        assertEquals(
            BlockedSurface.QUICK_SETTINGS,
            UiNodeInspector.inspect("com.android.systemui", null, siblingQsRoot, true, true)
        )

        val sliderPowerRoot = node(
            pkg = "com.android.systemui",
            children = listOf(
                node(cls = "android.widget.TextView", text = "Slide up to power off", clickable = false),
                node(cls = "android.widget.TextView", text = "Reboot", clickable = false)
            )
        )
        assertEquals(
            BlockedSurface.POWER_MENU,
            UiNodeInspector.inspect("com.android.systemui", null, sliderPowerRoot, true, true)
        )
    }

    @Test
    fun `detects Xiaomi tap to shut down power menu`() {
        val root = node(
            pkg = "miui.systemui.plugin",
            children = listOf(
                node(text = "Tap to shut down", clickable = true),
                node(text = "Reboot", clickable = true)
            )
        )
        assertEquals(
            BlockedSurface.POWER_MENU,
            UiNodeInspector.inspect("miui.systemui.plugin", null, root, true, true)
        )
    }
}
