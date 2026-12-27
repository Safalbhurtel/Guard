package com.safalguard.app.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.safalguard.app.R
import com.safalguard.app.SafalGuardApp
import com.safalguard.app.auth.AuthPromptActivity
import java.lang.ref.WeakReference

/**
 * Lightweight, zero-Compose-overhead Glassmorphism system overlay shown immediately
 * over blocked Power Menu or Quick Settings surfaces while the phone is locked.
 */
class ShieldOverlayManager(
    private val context: Context,
    private val onDismissRequested: (BlockedSurface) -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayRoot: View? = null
    private var currentSurface: BlockedSurface = BlockedSurface.NONE

    val isShowing: Boolean
        get() = overlayRoot != null

    fun show(surface: BlockedSurface) {
        if (surface == BlockedSurface.NONE) return
        if (overlayRoot != null && currentSurface == surface) return

        hide()

        val view = buildGlassShieldView(surface)
        val layoutType = when {
            Settings.canDrawOverlays(context) -> WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else -> WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }

        @Suppress("DEPRECATION")
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_FULLSCREEN or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurBehindRadius = 48
            }
        }

        runCatching {
            windowManager.addView(view, params)
            overlayRoot = view
            currentSurface = surface
            activeInstance = WeakReference(this)
        }
    }

    fun hide() {
        val existing = overlayRoot ?: return
        overlayRoot = null
        currentSurface = BlockedSurface.NONE
        runCatching {
            windowManager.removeViewImmediate(existing)
        }
    }

    private fun buildGlassShieldView(surface: BlockedSurface): View {
        val dp = { value: Float ->
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                context.resources.displayMetrics
            ).toInt()
        }

        val backdrop = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#E60B0F14"))
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    val dismissed = currentSurface
                    hide()
                    onDismissRequested(dismissed)
                    true
                } else {
                    false
                }
            }
        }

        val cardBackground = GradientDrawable().apply {
            setColor(Color.parseColor("#EB141A22"))
            cornerRadius = dp(22f).toFloat()
            setStroke(dp(1f), Color.parseColor("#FF242E3B"))
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = cardBackground
            setPadding(dp(24f), dp(26f), dp(24f), dp(22f))
            elevation = dp(10f).toFloat()
        }

        val emblemView = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        val badgeBg = GradientDrawable().apply {
            cornerRadius = dp(100f).toFloat()
            setColor(Color.parseColor("#1F10B981"))
            setStroke(dp(1f), Color.parseColor("#6610B981"))
        }
        val badge = TextView(context).apply {
            text = context.getString(R.string.overlay_badge)
            textSize = 11f
            setTypeface(Typeface.DEFAULT_BOLD)
            letterSpacing = 0.10f
            setTextColor(Color.parseColor("#10B981"))
            background = badgeBg
            setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
        }

        val title = TextView(context).apply {
            text = when (surface) {
                BlockedSurface.POWER_MENU -> context.getString(R.string.overlay_title_power_menu)
                BlockedSurface.QUICK_SETTINGS -> context.getString(R.string.overlay_title_quick_settings)
                BlockedSurface.NONE -> context.getString(R.string.overlay_title_default)
            }
            textSize = 21f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            gravity = Gravity.CENTER
            setPadding(0, dp(16f), 0, dp(8f))
        }

        val subtitle = TextView(context).apply {
            text = when (surface) {
                BlockedSurface.POWER_MENU -> context.getString(R.string.overlay_subtitle_power_menu)
                BlockedSurface.QUICK_SETTINGS -> context.getString(R.string.overlay_subtitle_quick_settings)
                BlockedSurface.NONE -> context.getString(R.string.overlay_subtitle_default)
            }
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setLineSpacing(dp(4f).toFloat(), 1f)
            setPadding(0, 0, 0, dp(22f))
        }

        val primaryButtonBg = GradientDrawable().apply {
            setColor(Color.parseColor("#10B981"))
            cornerRadius = dp(14f).toFloat()
        }

        val verifyButton = TextView(context).apply {
            text = context.getString(R.string.overlay_action_verify)
            textSize = 15f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.parseColor("#04120D"))
            gravity = Gravity.CENTER
            background = primaryButtonBg
            setPadding(dp(20f), dp(14f), dp(20f), dp(14f))
            isClickable = true
            setOnClickListener {
                val reason = if (surface == BlockedSurface.POWER_MENU) {
                    context.getString(R.string.overlay_reason_power_menu)
                } else {
                    context.getString(R.string.overlay_reason_quick_settings)
                }
                SafalGuardApp.instance.sessionManager.beginAuthFlow()
                hide()
                context.startActivity(AuthPromptActivity.createIntent(context, reason))
            }
        }

        val secondaryButtonBg = GradientDrawable().apply {
            cornerRadius = dp(14f).toFloat()
            setColor(Color.parseColor("#141A22"))
            setStroke(dp(1f), Color.parseColor("#242E3B"))
        }

        val dismissButton = TextView(context).apply {
            text = context.getString(R.string.overlay_action_dismiss)
            textSize = 14f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            background = secondaryButtonBg
            setPadding(dp(20f), dp(12f), dp(20f), dp(12f))
            isClickable = true
            setOnClickListener {
                val dismissed = currentSurface
                hide()
                onDismissRequested(dismissed)
            }
        }

        card.addView(
            emblemView,
            LinearLayout.LayoutParams(dp(58f), dp(58f)).apply {
                bottomMargin = dp(8f)
            }
        )
        card.addView(badge)
        card.addView(title)
        card.addView(subtitle)
        card.addView(
            verifyButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10f)
            }
        )
        card.addView(
            dismissButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val cardParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            val horizontalMargin = dp(24f)
            setMargins(horizontalMargin, 0, horizontalMargin, 0)
        }

        backdrop.addView(card, cardParams)
        return backdrop
    }

    companion object {
        @Volatile
        private var activeInstance: WeakReference<ShieldOverlayManager>? = null

        fun hideActiveOverlay() {
            activeInstance?.get()?.hide()
        }
    }
}
