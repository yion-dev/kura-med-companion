package com.medassist.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medassist.app.DefaultRoutines
import com.medassist.app.MedicineReminderTime
import com.medassist.app.ParsedLabel
import com.medassist.app.RoutineSlot
import com.medassist.app.ui.theme.MedAssistThemeTokens
import java.io.File

/**
 * Calm, editorial photography guide shown before capturing either the bottle label (Step 1)
 * or the physical pill itself (Step 2).
 */
@Composable
fun PhotoGuideScreen(
    stepLabel: String,
    title: String,
    subtitle: String,
    centerIcon: ImageVector,
    tips: List<Pair<ImageVector, String>>,
    primaryButtonText: String,
    skipButtonText: String,
    mood: AuraMood,
    onTakePhoto: () -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AmbientAuraBackground(mood = mood)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                    AppIcon(AppIcons.Back, "Back", size = 20.dp, tint = tokens.textPrimary)
                }
                Text(
                    text = stepLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                )
                Spacer(Modifier.size(44.dp))
            }

            // Scrollable body (illustration + tips) so compact screens / large fonts never clip CTAs.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Minimal luxury viewfinder illustration floating in open aura space.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(168.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(Color.White.copy(alpha = 0.04f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(28.dp)),
                    ) {
                        AppIcon(
                            icon = AppIcons.Frame,
                            contentDescription = null,
                            size = 112.dp,
                            tint = Color.White.copy(alpha = 0.20f),
                        )
                        AppIcon(
                            icon = centerIcon,
                            contentDescription = null,
                            size = 44.dp,
                            tint = Color.White,
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Light,
                            ),
                            color = tokens.textPrimary,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = tokens.textSecondary,
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        tips.forEach { (icon, tip) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                AppIcon(
                                    icon = icon,
                                    contentDescription = null,
                                    size = 19.dp,
                                    tint = tokens.textSecondary,
                                )
                                Text(
                                    text = tip,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                    color = tokens.textPrimary.copy(alpha = 0.88f),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            PrimaryWhitePillButton(
                text = primaryButtonText,
                onClick = onTakePhoto,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            ) {
                Text(
                    text = skipButtonText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                )
            }
        }
    }
}

/**
 * Shown right after capturing the bottle label photo: displays the large captured bottle photo
 * + extracted OCR fields and invites the user to continue to Step 2 (photographing the pill itself).
 */
@Composable
fun BottleExtractedSummaryScreen(
    bottlePhotoPath: String,
    parsed: ParsedLabel,
    error: String?,
    onRetakeBottle: () -> Unit,
    onContinueToPillGuide: () -> Unit,
    onSkipPillPhoto: () -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AmbientAuraBackground(mood = AuraMood.AFTERNOON)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                    AppIcon(AppIcons.Back, "Back", size = 20.dp, tint = tokens.textPrimary)
                }
                Text(
                    text = "BOTTLE LABEL READ",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                )
                Spacer(Modifier.size(44.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Larger bottle photo preview with subtle Retake button.
                if (bottlePhotoPath.isNotBlank() && File(bottlePhotoPath).isFile) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(228.dp)
                            .clip(RoundedCornerShape(20.dp)),
                    ) {
                        PillPhotoImage(
                            filePath = bottlePhotoPath,
                            contentDescription = "Captured bottle label photo",
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            onClick = onRetakeBottle,
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                AppIcon(AppIcons.Camera, null, size = 14.dp, tint = Color.White)
                                Text("Retake", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                    }
                }

                error?.let { MinimalNoticeLine(message = it, accent = tokens.accentAmber) }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "EXTRACTED FROM BOTTLE",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accentSage,
                    )
                    Text(
                        text = parsed.name.ifBlank { "Medicine detected — edit on next screen" },
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Light,
                        ),
                        color = tokens.textPrimary,
                    )
                    val subtitleMeta = listOfNotNull(
                        parsed.brandName.takeIf { it.isNotBlank() }?.let { "Brand on box: $it" },
                        parsed.purpose.takeIf { it.isNotBlank() },
                    ).joinToString("  ·  ")
                    if (subtitleMeta.isNotBlank()) {
                        Text(
                            text = subtitleMeta,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                        )
                    }
                }

                HorizontalDivider(color = tokens.hairline, thickness = 0.5.dp)

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExtractedLine("DOSE & FORM", listOf(parsed.dose, parsed.pillType).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Not detected" })
                    ExtractedLine("ROUTINE", parsed.routineSlots.joinToString(", ").ifBlank { "Morning" })
                    if (parsed.schedule.isNotBlank()) {
                        ExtractedLine("INSTRUCTIONS", parsed.schedule)
                    }
                    if (parsed.expiry.isNotBlank()) {
                        ExtractedLine("EXPIRY", parsed.expiry)
                    }
                }

                Text(
                    text = "Next, take a photo of the pill itself so Kura can detect its shape, color, and visual fingerprint.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                )
            }

            PrimaryWhitePillButton(
                text = "Next: Take pill photo",
                onClick = onContinueToPillGuide,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onSkipPillPhoto,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            ) {
                Text("Skip pill photo for now", color = tokens.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ExtractedLine(label: String, value: String) {
    val tokens = MedAssistThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
        Text(text = value, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
    }
}

data class PrescriptionDraftItem(
    val selected: Boolean,
    val name: String,
    val brandName: String,
    val purpose: String,
    val dose: String,
    val quantityPerDose: String,
    val pillType: String,
    val schedule: String,
    val reminderTimes: List<MedicineReminderTime>,
)

/**
 * Multi-medicine doctor prescription import screen: displays every medication detected on
 * the scanned prescription sheet with selectable checkboxes, pill counts, and customizable times.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrescriptionImportScreen(
    prescriptionPhotoPath: String,
    parsedItems: List<ParsedLabel>,
    defaultSlots: List<RoutineSlot>,
    rawText: String,
    busyMessage: String?,
    error: String?,
    onRetakePrescription: () -> Unit,
    onSaveAll: (List<PrescriptionDraftItem>) -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val drafts = remember(parsedItems) {
        mutableStateListOf<PrescriptionDraftItem>().apply {
            parsedItems.forEach { parsed ->
                val times = parsed.routineSlots.map { slot ->
                    DefaultRoutines.defaultTimeForSlot(slot, defaultSlots)
                }.ifEmpty {
                    listOf(MedicineReminderTime("Morning", 8, 0, true))
                }
                add(
                    PrescriptionDraftItem(
                        selected = true,
                        name = parsed.name,
                        brandName = parsed.brandName,
                        purpose = parsed.purpose,
                        dose = parsed.dose,
                        quantityPerDose = parsed.quantityPerDose,
                        pillType = parsed.pillType,
                        schedule = parsed.schedule,
                        reminderTimes = times,
                    ),
                )
            }
        }
    }

    // Track (itemIndex, timeIndex) when editing a specific medication's reminder time.
    var editingTimeTarget by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var editingDraftIndex by remember { mutableStateOf<Int?>(null) }

    editingTimeTarget?.let { (itemIdx, timeIdx) ->
        val item = drafts.getOrNull(itemIdx)
        val rt = item?.reminderTimes?.getOrNull(timeIdx)
        if (item != null && rt != null) {
            ObsidianTimePickerDialog(
                initialHour = rt.hour,
                initialMinute = rt.minute,
                title = "${item.name} reminder",
                onDismiss = { editingTimeTarget = null },
                onConfirm = { h, m ->
                    val updatedTimes = item.reminderTimes.mapIndexed { idx, existing ->
                        if (idx == timeIdx) {
                            existing.copy(label = DefaultRoutines.labelForHour(h), hour = h, minute = m)
                        } else {
                            existing
                        }
                    }.sortedBy { it.minutesSinceMidnight() }
                    drafts[itemIdx] = item.copy(reminderTimes = updatedTimes)
                    editingTimeTarget = null
                },
            )
        }
    }

    val selectedItems = drafts.filter { it.selected && it.name.isNotBlank() }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                    AppIcon(AppIcons.Back, "Back", size = 20.dp, tint = tokens.textPrimary)
                }
                Text(
                    text = "Doctor Prescription",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Light,
                    ),
                    color = tokens.textPrimary,
                )
                Spacer(Modifier.size(44.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (prescriptionPhotoPath.isNotBlank() && File(prescriptionPhotoPath).isFile) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .clip(RoundedCornerShape(18.dp)),
                    ) {
                        PillPhotoImage(
                            filePath = prescriptionPhotoPath,
                            contentDescription = "Scanned prescription photo",
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            onClick = onRetakePrescription,
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                AppIcon(AppIcons.Camera, null, size = 14.dp, tint = Color.White)
                                Text("Retake", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                    }
                }

                busyMessage?.let { MinimalBusyStrip(it) }
                error?.let { MinimalNoticeLine(message = it, accent = tokens.accentAmber) }

                if (drafts.isEmpty() && busyMessage == null) {
                    Text(
                        text = "No medicines were automatically extracted from this prescription. Tap Retake for a sharper photo or add medicines individually.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                    )
                } else {
                    Text(
                        text = "FOUND ${drafts.size} MEDICATION${if (drafts.size == 1) "" else "S"} · TAP ANY TIME TO ADJUST",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accentSage,
                    )

                    drafts.forEachIndexed { idx, item ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (item.selected) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.02f),
                            border = BorderStroke(
                                1.dp,
                                if (item.selected) Color.White.copy(alpha = 0.24f) else tokens.hairline,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name.ifBlank { "Unnamed medicine" },
                                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                            color = if (item.selected) tokens.textPrimary else tokens.textMuted,
                                        )
                                        val meta = listOfNotNull(
                                            item.brandName.takeIf { it.isNotBlank() }?.let { "Brand: $it" },
                                            "${item.quantityPerDose} ${item.pillType.lowercase()}",
                                            item.dose.takeIf { it.isNotBlank() },
                                        ).joinToString(" · ")
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = tokens.textSecondary,
                                        )
                                        if (item.purpose.isNotBlank()) {
                                            Text(
                                                text = item.purpose,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.accentSage,
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        IconButton(
                                            onClick = {
                                                editingDraftIndex = if (editingDraftIndex == idx) null else idx
                                            },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            AppIcon(
                                                icon = if (editingDraftIndex == idx) AppIcons.Check else AppIcons.Edit,
                                                contentDescription = "Edit ${item.name}",
                                                size = 18.dp,
                                                tint = if (editingDraftIndex == idx) tokens.accentSage else tokens.textSecondary,
                                            )
                                        }
                                        Surface(
                                            onClick = { drafts[idx] = item.copy(selected = !item.selected) },
                                            shape = CircleShape,
                                            color = if (item.selected) Color(0xFFF4F3EF) else Color.Transparent,
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (item.selected) {
                                                    AppIcon(AppIcons.Check, "Selected", size = 16.dp, tint = Color.Black)
                                                }
                                            }
                                        }
                                    }
                                }

                                // Inline editor so misread OCR names, doses, or pill counts can be fixed BEFORE saving!
                                if (editingDraftIndex == idx) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    ) {
                                        MinimalUnderlineField(
                                            label = "Medicine name",
                                            value = item.name,
                                            onValueChange = { drafts[idx] = item.copy(name = it) },
                                            placeholder = "e.g. Metformin",
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            MinimalUnderlineField(
                                                label = "Dose",
                                                value = item.dose,
                                                onValueChange = { drafts[idx] = item.copy(dose = it) },
                                                placeholder = "500 mg",
                                                modifier = Modifier.weight(1f),
                                            )
                                            MinimalUnderlineField(
                                                label = "Per dose",
                                                value = item.quantityPerDose,
                                                onValueChange = { drafts[idx] = item.copy(quantityPerDose = it) },
                                                placeholder = "1",
                                                modifier = Modifier.weight(0.6f),
                                            )
                                        }
                                    }
                                }

                                if (item.schedule.isNotBlank()) {
                                    Text(
                                        text = item.schedule,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                        color = tokens.textMuted,
                                    )
                                }

                                // Selectable exact reminder times per medicine
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    item.reminderTimes.forEachIndexed { tIdx, rt ->
                                        Surface(
                                            onClick = { editingTimeTarget = idx to tIdx },
                                            shape = RoundedCornerShape(50),
                                            color = Color(0xFFF4F3EF),
                                            modifier = Modifier.heightIn(min = 38.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            ) {
                                                AppIcon(AppIcons.Clock, null, size = 14.dp, tint = Color.Black)
                                                Text(
                                                    text = "${rt.label} · ${rt.formattedTime()}",
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    ),
                                                    color = Color.Black,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (rawText.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("SCANNED PRESCRIPTION TEXT", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                        Text(
                            text = rawText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = tokens.textSecondary.copy(alpha = 0.65f),
                        )
                    }
                }
            }

            PrimaryWhitePillButton(
                text = if (selectedItems.isEmpty()) {
                    "Select medicines to save"
                } else {
                    "Save ${selectedItems.size} medicine${if (selectedItems.size == 1) "" else "s"}"
                },
                enabled = selectedItems.isNotEmpty() && busyMessage == null,
                onClick = { onSaveAll(selectedItems) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onRetakePrescription,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            ) {
                Text("Retake prescription photo", color = tokens.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
