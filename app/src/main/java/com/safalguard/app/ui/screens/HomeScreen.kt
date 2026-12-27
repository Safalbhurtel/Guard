package com.safalguard.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safalguard.app.security.ProtectionConfig
import com.safalguard.app.ui.components.BetaBadge
import com.safalguard.app.ui.components.DarkGlassCard
import com.safalguard.app.ui.components.SkeletonBox
import com.safalguard.app.ui.components.StatusPill
import com.safalguard.app.ui.theme.AccentEmerald
import com.safalguard.app.ui.theme.GlassBorder
import com.safalguard.app.ui.theme.GlassCardBg
import com.safalguard.app.ui.theme.GlassCardElevated
import com.safalguard.app.ui.theme.InactiveGray
import com.safalguard.app.ui.theme.ObsidianBg
import com.safalguard.app.ui.theme.TextMuted
import com.safalguard.app.ui.theme.TextPrimary
import com.safalguard.app.util.ProtectionReadiness

@Composable
fun HomeScreen(
    isLoading: Boolean,
    readiness: ProtectionReadiness,
    config: ProtectionConfig,
    onToggleArmed: () -> Unit
) {
    val isArmed = !isLoading &&
        config.isProtectionEnabled &&
        readiness.corePermissionsReady &&
        readiness.deviceSecure

    val powerLockActive = isArmed && config.blockPowerMenu
    val quickSettingsActive = isArmed && config.blockQuickSettings
    val smsTrackerActive = !isLoading && config.isProtectionEnabled &&
        readiness.smsTrackerReady &&
        config.trustedContacts.isNotEmpty()
    val intruderCamActive = !isLoading && config.isProtectionEnabled &&
        config.intruderPhotoEnabled &&
        readiness.intruderCamReady

    val ringColor by animateColorAsState(
        targetValue = if (isArmed) AccentEmerald else GlassBorder,
        label = "shieldRingColor"
    )
    val iconColor by animateColorAsState(
        targetValue = if (isArmed) AccentEmerald else TextMuted,
        label = "shieldIconColor"
    )

    val pulseScale = if (isArmed) {
        val pulseTransition = rememberInfiniteTransition(label = "shieldPulse")
        val animated by pulseTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseScale"
        )
        animated
    } else {
        1.0f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "SafalGuard",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.align(Alignment.Start)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                SkeletonBox(
                    modifier = Modifier.size(168.dp),
                    cornerRadius = 84.dp
                )
                Spacer(modifier = Modifier.height(24.dp))
                SkeletonBox(
                    modifier = Modifier
                        .width(150.dp)
                        .height(30.dp),
                    cornerRadius = 15.dp
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(196.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(182.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .border(
                                width = 1.5.dp,
                                color = ringColor.copy(alpha = if (isArmed) 0.45f else 0.7f),
                                shape = CircleShape
                            )
                    )

                    Box(
                        modifier = Modifier
                            .size(152.dp)
                            .clip(CircleShape)
                            .background(if (isArmed) GlassCardElevated else GlassCardBg, CircleShape)
                            .border(1.5.dp, ringColor, CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onToggleArmed
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = iconColor,
                                modifier = Modifier.size(54.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isArmed) "ARMED" else "DISARMED",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                color = if (isArmed) AccentEmerald else TextPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                StatusPill(
                    label = if (readiness.deviceSecure) "Device Lock: Active" else "Device Lock: Not Set",
                    active = readiness.deviceSecure
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isLoading) {
                repeat(2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SkeletonBox(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp),
                            cornerRadius = 16.dp
                        )
                        SkeletonBox(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp),
                            cornerRadius = 16.dp
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleStatusTile(
                        label = "Power Lock",
                        active = powerLockActive,
                        isBeta = true,
                        modifier = Modifier.weight(1f)
                    )
                    ModuleStatusTile(
                        label = "Quick Settings",
                        active = quickSettingsActive,
                        isBeta = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleStatusTile(
                        label = "SMS Tracker",
                        active = smsTrackerActive,
                        modifier = Modifier.weight(1f)
                    )
                    ModuleStatusTile(
                        label = "Intruder Cam",
                        active = intruderCamActive,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ModuleStatusTile(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    isBeta: Boolean = false
) {
    DarkGlassCard(
        modifier = modifier,
        cornerRadius = 16.dp,
        borderColor = if (active) AccentEmerald.copy(alpha = 0.35f) else GlassBorder,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) AccentEmerald else InactiveGray)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (isBeta) 12.5.sp else 13.5.sp
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isBeta) {
                Spacer(modifier = Modifier.width(4.dp))
                BetaBadge()
            }
        }
    }
}
