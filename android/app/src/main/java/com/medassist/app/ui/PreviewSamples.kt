package com.medassist.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import com.medassist.app.AppDisplayMode
import com.medassist.app.DefaultRoutines
import com.medassist.app.DoseHistoryHelper
import com.medassist.app.DoseLogEntry
import com.medassist.app.Medicine
import com.medassist.app.MedicineReminderTime
import com.medassist.app.ParsedLabel
import com.medassist.app.UserMedicationStats
import com.medassist.app.UserProfile
import com.medassist.app.ui.theme.MedAssistTheme
import com.medassist.app.ui.theme.MedAssistThemeTokens
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

internal object PreviewSampleData {
    val profile = UserProfile(
        name = "Auntie Mei",
        age = "68",
        bloodType = "O+",
        allergies = listOf("Penicillin", "NSAIDs"),
        conditions = listOf("Hypertension", "Type 2 Diabetes"),
        clinicOrDoctor = "Outram Polyclinic",
        caregiverName = "Daniel Tan",
        caregiverPhone = "+65 9123 4567",
    )

    val routineSlots = DefaultRoutines.DEFAULT_SLOTS

    val medicines = listOf(
        Medicine(
            id = "med_metformin",
            name = "Metformin",
            brandName = "Glucophage",
            dose = "500 mg",
            schedule = "Twice daily after meals",
            labelText = "Metformin 500 mg",
            purpose = "Blood sugar control",
            pillType = "Tablet",
            pillShape = "Oval",
            pillColor = "White",
            pillSize = "Large",
            pillScored = true,
            reminderTimes = listOf(
                MedicineReminderTime("Morning", 8, 0),
                MedicineReminderTime("Evening", 19, 0),
            ),
        ),
        Medicine(
            id = "med_amlodipine",
            name = "Amlodipine",
            brandName = "Norvasc",
            dose = "5 mg",
            schedule = "Once daily in the morning",
            labelText = "Amlodipine 5 mg",
            purpose = "Blood pressure",
            pillType = "Tablet",
            pillShape = "Octagon",
            pillColor = "White",
            pillSize = "Small",
            reminderTimes = listOf(
                MedicineReminderTime("Morning", 8, 0),
            ),
        ),
        Medicine(
            id = "med_omeprazole",
            name = "Omeprazole",
            brandName = "Losec",
            dose = "20 mg",
            schedule = "Once daily before breakfast",
            labelText = "Omeprazole 20 mg",
            purpose = "Stomach protection",
            pillType = "Capsule",
            pillShape = "Capsule",
            pillColor = "Pink",
            pillSecondaryColor = "White",
            pillSize = "Medium",
            reminderTimes = listOf(
                MedicineReminderTime("Morning", 8, 0),
            ),
        ),
    )

    // Matches DefaultRoutines.buildTodayReminders key format: "${rt.key}_${med.id}"
    val takenToday: Set<String> = setOf("08:00_med_omeprazole")

    fun doseHistory(nowMs: Long = System.currentTimeMillis()): List<DoseLogEntry> {
        val dayMs = 24L * 60L * 60L * 1000L
        return listOf(
            DoseLogEntry(
                medicineId = "med_omeprazole",
                medicineName = "Omeprazole",
                dose = "20 mg",
                slotLabel = "Morning",
                timestampMs = nowMs - 2L * 60L * 60L * 1000L,
                slotKey = "08:00_med_omeprazole",
            ),
            DoseLogEntry(
                medicineId = "med_metformin",
                medicineName = "Metformin",
                dose = "500 mg",
                slotLabel = "Evening",
                timestampMs = nowMs - dayMs + 60L * 60L * 1000L,
                slotKey = "19:00_med_metformin",
            ),
            DoseLogEntry(
                medicineId = "med_amlodipine",
                medicineName = "Amlodipine",
                dose = "5 mg",
                slotLabel = "Morning",
                timestampMs = nowMs - dayMs - 2L * 60L * 60L * 1000L,
                slotKey = "08:00_med_amlodipine",
            ),
        )
    }

    fun stats(nowMs: Long = System.currentTimeMillis()): UserMedicationStats =
        DoseHistoryHelper.buildStats(
            medicines = medicines,
            routineSlots = routineSlots,
            takenToday = takenToday,
            doseHistory = doseHistory(nowMs),
        )

    val parsedLabel = ParsedLabel(
        name = "Metformin",
        dose = "500 mg",
        schedule = "Take 1 tablet twice daily after meals",
        brandName = "Glucophage",
        purpose = "Blood sugar control",
        expiry = "08/2027",
        pillType = "Tablet",
        quantityPerDose = "1",
        routineSlots = listOf("Morning", "Evening"),
    )
}

@Composable
internal fun PreviewMainTabShell(
    displayMode: AppDisplayMode = AppDisplayMode.DAYLIGHT_LIGHT,
    mood: AuraMood = AuraMood.MORNING,
    selectedTab: MainTab = MainTab.TODAY,
    content: @Composable () -> Unit,
) {
    MedAssistTheme(displayMode = displayMode) {
        val hazeState = rememberHazeState()
        val isPreview = LocalInspectionMode.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MedAssistThemeTokens.colors.canvas),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isPreview) Modifier else Modifier.hazeSource(hazeState)),
            ) {
                AmbientAuraBackground(mood = mood)
                content()
            }
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                ObsidianCenterCameraDock(
                    hazeState = hazeState,
                    selectedTab = selectedTab,
                    onSelectTab = {},
                    onCheckPillCamera = {},
                )
            }
        }
    }
}
