package com.medassist.app

/**
 * Localized on-device spoken phrases for English, Mandarin, Malay, and Tamil
 * so TTS speaks naturally in the user's chosen language instead of reading
 * English sentences with a non-English voice.
 */
object VoicePhrases {

    fun matchConfirmed(lang: AppLanguage, name: String, dose: String, schedule: String): String {
        val detail = listOf(dose, schedule).filter { it.isNotBlank() }.joinToString(", ")
        return when (lang) {
            AppLanguage.ENGLISH -> {
                val tail = if (detail.isNotBlank()) ", $detail" else ""
                "This matches your ${name}${tail}. Please still verify with the box."
            }
            AppLanguage.MANDARIN -> {
                val tail = if (detail.isNotBlank()) "，$detail" else ""
                "这与您的${name}${tail}相符。请仍核对药盒。"
            }
            AppLanguage.MALAY -> {
                val tail = if (detail.isNotBlank()) ", $detail" else ""
                "Ini sepadan dengan ${name}${tail} anda. Sila semak kotak ubat juga."
            }
            AppLanguage.TAMIL -> {
                val tail = if (detail.isNotBlank()) ", $detail" else ""
                "இது உங்கள் ${name}${tail} மருந்துடன் பொருந்துகிறது. மருந்து பெட்டியையும் சரிபார்க்கவும்."
            }
        }
    }

    fun wrongMedicine(lang: AppLanguage, detectedName: String, expectedNames: List<String>): String {
        val expected = expectedNames.joinToString(", ").ifBlank { "your scheduled medicine" }
        return when (lang) {
            AppLanguage.ENGLISH ->
                "Warning. This looks like ${detectedName}, not ${expected}. Please stop and check the medicine box."
            AppLanguage.MANDARIN ->
                "注意。这看起来像${detectedName}，不是当前提醒的${expected}。请停下来核对药盒。"
            AppLanguage.MALAY ->
                "Amaran. Ini kelihatan seperti ${detectedName}, bukan ${expected}. Sila berhenti dan semak kotak ubat."
            AppLanguage.TAMIL ->
                "எச்சரிக்கை. இது ${detectedName} போல் உள்ளது, ${expected} அல்ல. நிறுத்தி மருந்து பெட்டியைச் சரிபார்க்கவும்."
        }
    }

    fun uncertainTwo(lang: AppLanguage, name1: String, name2: String): String = when (lang) {
        AppLanguage.ENGLISH ->
            "I am not sure. This looks similar to ${name1} and ${name2}. Please check the medicine box."
        AppLanguage.MANDARIN ->
            "我不确定。这看起来与${name1}和${name2}都很相似。请核对药盒。"
        AppLanguage.MALAY ->
            "Saya tidak pasti. Ini kelihatan serupa dengan ${name1} dan ${name2}. Sila semak kotak ubat."
        AppLanguage.TAMIL ->
            "எனக்கு உறுதியாகத் தெரியவில்லை. இது ${name1} மற்றும் ${name2} ஆகியவற்றுடன் ஒத்திருக்கிறது. மருந்து பெட்டியைச் சரிபார்க்கவும்."
    }

    fun uncertainSingle(lang: AppLanguage, name: String): String = when (lang) {
        AppLanguage.ENGLISH ->
            "I am not sure. This looks somewhat like your ${name}, but with only one pill saved I cannot rule out a look-alike. Please check the medicine box."
        AppLanguage.MANDARIN ->
            "我不确定。这有点像您的${name}，但因为只保存了一种药，无法排除相似药片。请核对药盒。"
        AppLanguage.MALAY ->
            "Saya tidak pasti. Ini agak serupa dengan ${name} anda, tetapi dengan hanya satu ubat disimpan, saya tidak dapat menolak ubat yang serupa. Sila semak kotak ubat."
        AppLanguage.TAMIL ->
            "எனக்கு உறுதியாகத் தெரியவில்லை. இது உங்கள் ${name} போல் உள்ளது, ஆனால் ஒரு மருந்து மட்டுமே சேமிக்கப்பட்டுள்ளதால் உறுதி செய்ய முடியாது. மருந்து பெட்டியைச் சரிபார்க்கவும்."
    }

    fun noMatch(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH ->
            "This does not match any of your saved pills. Please check the medicine box."
        AppLanguage.MANDARIN ->
            "这与您保存的任何药片都不相符。请核对药盒。"
        AppLanguage.MALAY ->
            "Ini tidak sepadan dengan mana-mana ubat anda yang disimpan. Sila semak kotak ubat."
        AppLanguage.TAMIL ->
            "இது உங்கள் சேமிக்கப்பட்ட எந்த மருந்துடனும் பொருந்தவில்லை. மருந்து பெட்டியைச் சரிபார்க்கவும்."
    }

    fun liveProvisionalMatch(lang: AppLanguage, name: String, dose: String): String {
        val d = if (dose.isNotBlank()) " $dose" else ""
        return when (lang) {
            AppLanguage.ENGLISH -> "Looks like ${name}${d}. Tap the green button to confirm."
            AppLanguage.MANDARIN -> "看起来像${name}${d}。请点击绿色按钮确认。"
            AppLanguage.MALAY -> "Kelihatan seperti ${name}${d}. Ketik butang hijau untuk sahkan."
            AppLanguage.TAMIL -> "${name}${d} போல் உள்ளது. உறுதிப்படுத்த பச்சை பொத்தானைத் தட்டவும்."
        }
    }

    fun markedTaken(lang: AppLanguage, name: String): String = when (lang) {
        AppLanguage.ENGLISH -> "Marked ${name} as taken."
        AppLanguage.MANDARIN -> "已记录服用了${name}。"
        AppLanguage.MALAY -> "${name} ditanda telah diambil."
        AppLanguage.TAMIL -> "${name} எடுத்ததாக குறிக்கப்பட்டது."
    }

    fun reminderNotificationTitle(lang: AppLanguage, slotLabel: String, formattedTime: String): String = when (lang) {
        AppLanguage.ENGLISH -> "$slotLabel medicine · $formattedTime"
        AppLanguage.MANDARIN -> "${slotLabel}服药提醒 · $formattedTime"
        AppLanguage.MALAY -> "Ubat $slotLabel · $formattedTime"
        AppLanguage.TAMIL -> "$slotLabel மருந்து · $formattedTime"
    }

    fun reminderNotificationBody(lang: AppLanguage, medSummary: String): String = when (lang) {
        AppLanguage.ENGLISH -> "Time to take: ${medSummary}. Tap to check your pill or bottle in Kura."
        AppLanguage.MANDARIN -> "该服药了：${medSummary}。点击在 Kura 中核对药片或药瓶。"
        AppLanguage.MALAY -> "Masa untuk makan ubat: ${medSummary}. Ketik untuk semak pil atau botol di Kura."
        AppLanguage.TAMIL -> "மருந்து எடுக்கும் நேரம்: ${medSummary}. Kura-வில் மாத்திரை அல்லது பாட்டிலைச் சரிபார்க்க தட்டவும்."
    }

    fun remainingSlotReminder(lang: AppLanguage, remainingNames: List<String>): String {
        val list = remainingNames.joinToString(", ")
        return when (lang) {
            AppLanguage.ENGLISH -> "Still to check for this time: ${list}."
            AppLanguage.MANDARIN -> "本次还有未核对的药物：${list}。"
            AppLanguage.MALAY -> "Masih perlu disemak untuk waktu ini: ${list}."
            AppLanguage.TAMIL -> "இந்த நேரத்திற்கு இன்னும் சரிபார்க்க வேண்டியவை: ${list}."
        }
    }

    fun enrollmentPhotoSaved(lang: AppLanguage, count: Int, max: Int, name: String): String = when (lang) {
        AppLanguage.ENGLISH -> when (count) {
            1 -> "Saved photo 1 of $max for $name. Next, rotate the front side slightly for photo 2."
            2 -> "Saved photo 2 of $max for $name. Now flip the pill over to capture the back side."
            3 -> "Saved photo 3 of $max for $name. Ready for checking. Take 1 more angled back photo for best accuracy."
            else -> "Saved photo $count of $max for $name. Ready for pill checking."
        }
        AppLanguage.MANDARIN -> when (count) {
            1 -> "已保存${name}的第1张照片，共${max}张。接下来请微微旋转正面拍摄第2张。"
            2 -> "已保存${name}的第2张照片。现在请将药片翻面，拍摄背面。"
            3 -> "已保存${name}的第3张照片，可以开始核对。建议再拍一张背面角度以提高准确度。"
            else -> "已保存${name}的第${count}张照片，共${max}张，可以开始核对。"
        }
        AppLanguage.MALAY -> when (count) {
            1 -> "Foto 1 daripada $max untuk $name disimpan. Seterusnya, sengetkan bahagian hadapan sedikit."
            2 -> "Foto 2 daripada $max disimpan. Sekarang terbalikkan pil untuk tangkap bahagian belakang."
            3 -> "Foto 3 daripada $max disimpan. Sedia untuk semakan. Ambil 1 lagi sudut belakang untuk ketepatan terbaik."
            else -> "Foto $count daripada $max untuk $name disimpan. Sedia untuk semakan pil."
        }
        AppLanguage.TAMIL -> when (count) {
            1 -> "$name மருந்தின் $max-இல் 1-வது புகைப்படம் சேமிக்கப்பட்டது. அடுத்து முன்பக்கத்தை சிறிது திருப்பி எடுக்கவும்."
            2 -> "$name மருந்தின் 2-வது புகைப்படம் சேமிக்கப்பட்டது. இப்போது மாத்திரையை திருப்பி பின்பக்கத்தை எடுக்கவும்."
            3 -> "$name மருந்தின் 3-வது புகைப்படம் சேமிக்கப்பட்டது. சரிபார்ப்புக்கு தயார்."
            else -> "$name மருந்தின் $count-வது புகைப்படம் சேமிக்கப்பட்டது. சரிபார்ப்புக்கு தயார்."
        }
    }

    fun addMedicineFirst(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Add a medicine first before checking your pill or bottle."
        AppLanguage.MANDARIN -> "核对药片或药瓶前，请先添加一种药物。"
        AppLanguage.MALAY -> "Sila tambah ubat dahulu sebelum menyemak pil atau botol anda."
        AppLanguage.TAMIL -> "மாத்திரை அல்லது பாட்டிலை சரிபார்க்கும் முன் முதலில் ஒரு மருந்தைச் சேர்க்கவும்."
    }

    fun couldNotReadPhoto(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Could not read this photo. Please try again in bright light."
        AppLanguage.MANDARIN -> "无法识别此照片，请在明亮光线下重试。"
        AppLanguage.MALAY -> "Tidak dapat membaca foto ini. Sila cuba lagi dalam cahaya terang."
        AppLanguage.TAMIL -> "இந்த புகைப்படத்தைப் படிக்க முடியவில்லை. பிரகாசமான வெளிச்சத்தில் மீண்டும் முயற்சிக்கவும்."
    }

    fun medicalIdSummary(lang: AppLanguage, profile: UserProfile, medicineNames: List<String>): String {
        val name = profile.name.ifBlank { "User" }
        val allergies = profile.allergies.joinToString(", ")
        val conditions = profile.conditions.joinToString(", ")
        val meds = medicineNames.joinToString(", ")
        return when (lang) {
            AppLanguage.ENGLISH -> buildString {
                append("Medical ID for $name. ")
                if (profile.age.isNotBlank()) append("Age ${profile.age}. ")
                if (profile.bloodType.isNotBlank()) append("Blood type ${profile.bloodType}. ")
                if (allergies.isNotBlank()) append("Allergies: $allergies. ") else append("No allergies listed. ")
                if (conditions.isNotBlank()) append("Conditions: $conditions. ")
                if (meds.isNotBlank()) append("Active medicines: $meds. ")
                if (profile.caregiverName.isNotBlank()) {
                    append("Emergency contact: ${profile.caregiverName}")
                    if (profile.caregiverPhone.isNotBlank()) append(", ${profile.caregiverPhone}")
                    append(".")
                }
            }
            AppLanguage.MANDARIN -> buildString {
                append("${name}的医疗档案。")
                if (profile.age.isNotBlank()) append("年龄${profile.age}岁。")
                if (profile.bloodType.isNotBlank()) append("血型${profile.bloodType}。")
                if (allergies.isNotBlank()) append("过敏史：${allergies}。") else append("无已知过敏。")
                if (conditions.isNotBlank()) append("病史：${conditions}。")
                if (meds.isNotBlank()) append("当前用药：${meds}。")
                if (profile.caregiverName.isNotBlank()) {
                    append("紧急联系人：${profile.caregiverName}")
                    if (profile.caregiverPhone.isNotBlank()) append("，电话${profile.caregiverPhone}")
                    append("。")
                }
            }
            AppLanguage.MALAY -> buildString {
                append("ID Perubatan untuk $name. ")
                if (profile.age.isNotBlank()) append("Umur ${profile.age}. ")
                if (profile.bloodType.isNotBlank()) append("Jenis darah ${profile.bloodType}. ")
                if (allergies.isNotBlank()) append("Alahan: $allergies. ") else append("Tiada alahan disenaraikan. ")
                if (conditions.isNotBlank()) append("Keadaan kesihatan: $conditions. ")
                if (meds.isNotBlank()) append("Ubat aktif: $meds. ")
                if (profile.caregiverName.isNotBlank()) {
                    append("Kenalan kecemasan: ${profile.caregiverName}")
                    if (profile.caregiverPhone.isNotBlank()) append(", ${profile.caregiverPhone}")
                    append(".")
                }
            }
            AppLanguage.TAMIL -> buildString {
                append("$name மருத்துவ அடையாளம். ")
                if (profile.age.isNotBlank()) append("வயது ${profile.age}. ")
                if (profile.bloodType.isNotBlank()) append("ரத்த வகை ${profile.bloodType}. ")
                if (allergies.isNotBlank()) append("ஒவ்வாமைகள்: $allergies. ") else append("ஒவ்வாமை இல்லை. ")
                if (conditions.isNotBlank()) append("உடல்நிலைகள்: $conditions. ")
                if (meds.isNotBlank()) append("தற்போதைய மருந்துகள்: $meds. ")
                if (profile.caregiverName.isNotBlank()) {
                    append("அவசர தொடர்பு: ${profile.caregiverName}")
                    if (profile.caregiverPhone.isNotBlank()) append(", ${profile.caregiverPhone}")
                    append(".")
                }
            }
        }
    }
}
