package com.safalguard.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.safalguard.app.security.ProtectionConfig
import com.safalguard.app.ui.components.DarkGlassCard
import com.safalguard.app.ui.components.FlatAccentButton
import com.safalguard.app.ui.theme.AccentEmerald
import com.safalguard.app.ui.theme.GlassBorder
import com.safalguard.app.ui.theme.GlassCardBg
import com.safalguard.app.ui.theme.GlassCardElevated
import com.safalguard.app.ui.theme.ObsidianBg
import com.safalguard.app.ui.theme.TextMuted
import com.safalguard.app.ui.theme.TextPrimary
import com.safalguard.app.util.CountryCode
import com.safalguard.app.util.CountryCodes

@Composable
fun SmsScreen(
    config: ProtectionConfig,
    isTestingGps: Boolean,
    onAddContact: (String) -> Boolean,
    onPickFromContacts: () -> Unit,
    onRemoveContact: (String) -> Unit,
    onSaveKeywords: (String, String) -> Unit,
    onTestOfflineGps: () -> Unit
) {
    val context = LocalContext.current
    var selectedCountry by remember { mutableStateOf(CountryCodes.detectDefault(context)) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var phoneInput by remember { mutableStateOf("") }

    var locInput by remember(config.locationKeyword) { mutableStateOf(config.locationKeyword) }
    var sirenInput by remember(config.sirenKeyword) { mutableStateOf(config.sirenKeyword) }
    var revealKeywords by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "SMS Commands",
            style = MaterialTheme.typography.headlineSmall
        )

        // Trusted Contacts (unlimited, country flags + optional privacy-first Contact Picker)
        DarkGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trusted Contacts",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${config.trustedContacts.size} saved",
                    style = MaterialTheme.typography.labelMedium.copy(color = AccentEmerald)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Only trusted numbers trigger GPS or siren. Contacts picker reads only your chosen number.",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(GlassCardElevated)
                        .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                        .clickable { showCountryPicker = true }
                        .padding(horizontal = 10.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedCountry.flagEmoji} ${selectedCountry.dialCode}",
                        fontSize = 14.sp,
                        color = TextPrimary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "Select country code",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    placeholder = { Text("9800000000", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = safalFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onPickFromContacts,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(GlassCardElevated)
                        .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Contacts,
                        contentDescription = "Pick from contacts",
                        tint = AccentEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlatAccentButton(
                text = "Add Trusted Number",
                onClick = {
                    val raw = phoneInput.trim()
                    val fullNumber = if (raw.startsWith("+")) {
                        raw
                    } else {
                        "${selectedCountry.dialCode}${raw.trimStart('0')}"
                    }
                    if (onAddContact(fullNumber)) {
                        phoneInput = ""
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (config.trustedContacts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    config.trustedContacts.forEach { number ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(GlassCardElevated)
                                .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = number,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            IconButton(
                                onClick = { onRemoveContact(number) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove contact",
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Secret Commands (masked by default + case-insensitive)
        DarkGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Secret Keywords",
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = { revealKeywords = !revealKeywords },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (revealKeywords) {
                            Icons.Rounded.VisibilityOff
                        } else {
                            Icons.Rounded.Visibility
                        },
                        contentDescription = "Toggle keyword visibility",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Case doesn't matter (LOC, loc, LoC). Hidden from shoulder surfing.",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(modifier = Modifier.height(12.dp))

            val transformation = if (revealKeywords) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = locInput,
                    onValueChange = { locInput = it.take(24) },
                    label = { Text("Location", color = TextMuted) },
                    singleLine = true,
                    visualTransformation = transformation,
                    colors = safalFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = sirenInput,
                    onValueChange = { sirenInput = it.take(24) },
                    label = { Text("Siren", color = TextMuted) },
                    singleLine = true,
                    visualTransformation = transformation,
                    colors = safalFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlatAccentButton(
                text = "Save Keywords",
                onClick = { onSaveKeywords(locInput, sirenInput) },
                filled = false,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Offline GPS Test
        DarkGlassCard {
            Text(
                text = "Offline Satellite GPS",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = config.lastCoordsText.ifBlank {
                    "No fix captured yet. Uses GPS_PROVIDER with 15s last-known fallback."
                },
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(14.dp))
            FlatAccentButton(
                text = if (isTestingGps) "Acquiring GPS Fix..." else "Test Offline GPS",
                enabled = !isTestingGps,
                onClick = onTestOfflineGps,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showCountryPicker) {
        CountryPickerDialog(
            onSelect = { country ->
                selectedCountry = country
                showCountryPicker = false
            },
            onDismiss = { showCountryPicker = false }
        )
    }
}

@Composable
private fun CountryPickerDialog(
    onSelect: (CountryCode) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            CountryCodes.ALL
        } else {
            CountryCodes.ALL.filter {
                it.name.lowercase().contains(q) ||
                    it.dialCode.contains(q) ||
                    it.iso.lowercase().contains(q)
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(GlassCardBg)
                .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Select Country Code",
                style = MaterialTheme.typography.titleMedium
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search country or +code", color = TextMuted) },
                singleLine = true,
                colors = safalFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
            ) {
                items(filtered, key = { it.iso }) { country ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(country) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${country.flagEmoji}  ${country.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = country.dialCode,
                            style = MaterialTheme.typography.labelMedium.copy(color = AccentEmerald)
                        )
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = GlassBorder)
                }
            }
        }
    }
}

@Composable
private fun safalFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AccentEmerald,
    unfocusedBorderColor = GlassBorder,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = AccentEmerald,
    focusedContainerColor = GlassCardElevated,
    unfocusedContainerColor = GlassCardElevated
)
