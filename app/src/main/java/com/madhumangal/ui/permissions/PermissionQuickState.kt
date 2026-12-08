package com.madhumangal.ui.permissions

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.madhumangal.BuildConfig
import com.madhumangal.assist.MadhumangalAccessibilityService
import com.madhumangal.assist.MadhumangalVoiceInteractionService

enum class PermissionGroup {
    CORE,
    OPTIONAL
}

enum class AppPermissionId {
    MICROPHONE,
    DEFAULT_ASSISTANT,
    NOTIFICATIONS,
    OVERLAY,
    BATTERY_UNRESTRICTED,
    CALENDAR,
    ACCESSIBILITY_SCAN
}

data class PermissionItemState(
    val id: AppPermissionId,
    val group: PermissionGroup,
    val titleEn: String,
    val titleHi: String,
    val descriptionEn: String,
    val descriptionHi: String,
    val isGranted: Boolean
) {
    fun title(isHindi: Boolean): String = if (isHindi) titleHi else titleEn
    fun description(isHindi: Boolean): String = if (isHindi) descriptionHi else descriptionEn
}

data class PermissionQuickState(
    val items: List<PermissionItemState>
) {
    val coreItems: List<PermissionItemState>
        get() = items.filter { it.group == PermissionGroup.CORE }

    val optionalItems: List<PermissionItemState>
        get() = items.filter { it.group == PermissionGroup.OPTIONAL }

    val ungrantedCount: Int
        get() = items.count { !it.isGranted }

    val coreUngrantedCount: Int
        get() = coreItems.count { !it.isGranted }

    val optionalUngrantedCount: Int
        get() = optionalItems.count { !it.isGranted }

    val allGranted: Boolean
        get() = ungrantedCount == 0

    fun isGranted(id: AppPermissionId): Boolean =
        items.firstOrNull { it.id == id }?.isGranted ?: false
}

/**
 * Centralized evaluator for all Core and Optional app permissions.
 * Pure [fromSnapshot] builder enables deterministic JUnit testing without Android framework mocks.
 */
object PermissionQuickStateEvaluator {

    private val VOICE_INTERACTION_CLASS = MadhumangalVoiceInteractionService::class.java.name

    fun fromSnapshot(
        hasMicrophone: Boolean,
        isDefaultAssistant: Boolean,
        hasNotifications: Boolean,
        hasOverlay: Boolean,
        isBatteryUnrestricted: Boolean,
        hasCalendar: Boolean = false,
        isAccessibilityEnabled: Boolean = false
    ): PermissionQuickState = PermissionQuickState(
        items = listOf(
            PermissionItemState(
                id = AppPermissionId.MICROPHONE,
                group = PermissionGroup.CORE,
                titleEn = "Microphone (RECORD_AUDIO)",
                titleHi = "माइक्रोफ़ोन (RECORD_AUDIO)",
                descriptionEn = "Required for voice wake, live speech recognition, and audio notes.",
                descriptionHi = "वॉइस वेक, लाइव स्पीच और ऑडियो नोट्स के लिए आवश्यक।",
                isGranted = hasMicrophone
            ),
            PermissionItemState(
                id = AppPermissionId.DEFAULT_ASSISTANT,
                group = PermissionGroup.OPTIONAL,
                titleEn = "Default Digital Assistant",
                titleHi = "डिफ़ॉल्ट डिजिटल असिस्टेंट",
                descriptionEn = "Launch Madhumangal via power-button long press or corner swipe.",
                descriptionHi = "पावर बटन या कॉर्नर स्वाइप से मधुमंगल असिस्टेंट खोलें।",
                isGranted = isDefaultAssistant
            ),
            PermissionItemState(
                id = AppPermissionId.NOTIFICATIONS,
                group = PermissionGroup.OPTIONAL,
                titleEn = "Notifications",
                titleHi = "नोटिफ़िकेशन",
                descriptionEn = "Shows active recording controls, reminders, and background status.",
                descriptionHi = "रिकॉर्डिंग नियंत्रण, रिमाइंडर और बैकग्राउंड स्थिति दिखाता है।",
                isGranted = hasNotifications
            ),
            PermissionItemState(
                id = AppPermissionId.OVERLAY,
                group = PermissionGroup.OPTIONAL,
                titleEn = "Draw Over Other Apps",
                titleHi = "अन्य ऐप्स के ऊपर दिखाएं (Overlay)",
                descriptionEn = "Enables the floating assist bubble and live screen-scan overlay.",
                descriptionHi = "फ़्लोटिंग असिस्ट बबल और स्क्रीन-स्कैन ओवरले के लिए।",
                isGranted = hasOverlay
            ),
            PermissionItemState(
                id = AppPermissionId.BATTERY_UNRESTRICTED,
                group = PermissionGroup.OPTIONAL,
                titleEn = "Battery Unrestricted",
                titleHi = "बैटरी प्रतिबंध मुक्त",
                descriptionEn = "Prevents Android from killing always-listening or background sync.",
                descriptionHi = "बैकग्राउंड में सुनने और सिंक को बंद होने से रोकता है।",
                isGranted = isBatteryUnrestricted
            ),
            PermissionItemState(
                id = AppPermissionId.CALENDAR,
                group = PermissionGroup.OPTIONAL,
                titleEn = "Calendar Access",
                titleHi = "कैलेंडर अनुमति",
                descriptionEn = "Allows voice reminders to create or read calendar events.",
                descriptionHi = "वॉइस रिमाइंडर द्वारा कैलेंडर इवेंट बनाने और पढ़ने के लिए।",
                isGranted = hasCalendar
            ),
            PermissionItemState(
                id = AppPermissionId.ACCESSIBILITY_SCAN,
                group = PermissionGroup.OPTIONAL,
                titleEn = "Screen Text Reader (Accessibility)",
                titleHi = "स्क्रीन टेक्स्ट रीडर (Accessibility)",
                descriptionEn = "100% FOSS on-screen text & QR scan across apps.",
                descriptionHi = "ऐप्स पर स्क्रीन टेक्स्ट और QR स्कैन के लिए।",
                isGranted = isAccessibilityEnabled
            )
        )
    )

    fun evaluate(context: Context): PermissionQuickState {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val hasOverlay = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

        val isBatteryUnrestricted = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        }.getOrDefault(false)

        val hasCalendar = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_CALENDAR
            ) == PackageManager.PERMISSION_GRANTED

        val isAccessibility = runCatching {
            MadhumangalAccessibilityService.isEnabled(context)
        }.getOrDefault(false)

        return fromSnapshot(
            hasMicrophone = hasMic,
            isDefaultAssistant = isDefaultAssistantHeld(context),
            hasNotifications = hasNotif,
            hasOverlay = hasOverlay,
            isBatteryUnrestricted = isBatteryUnrestricted,
            hasCalendar = hasCalendar,
            isAccessibilityEnabled = isAccessibility
        )
    }

    fun isDefaultAssistantHeld(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleHeld = runCatching {
                val rm = context.getSystemService(RoleManager::class.java)
                rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                    rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            }.getOrDefault(false)
            if (roleHeld) return true
        }
        val pkg = BuildConfig.APPLICATION_ID.ifBlank { context.packageName }
        val assistantSetting = runCatching {
            Settings.Secure.getString(context.contentResolver, "assistant")
        }.getOrNull()
        if (isDefaultAssistantComponent(assistantSetting, pkg, VOICE_INTERACTION_CLASS)) {
            return true
        }
        val voiceSetting = runCatching {
            Settings.Secure.getString(context.contentResolver, "voice_interaction_service")
        }.getOrNull()
        return isDefaultAssistantComponent(voiceSetting, pkg, VOICE_INTERACTION_CLASS)
    }

    fun isDefaultAssistantComponent(
        settingValue: String?,
        packageName: String,
        serviceClassName: String = VOICE_INTERACTION_CLASS
    ): Boolean {
        val raw = settingValue?.trim().orEmpty()
        if (raw.isEmpty()) return false
        val slashIndex = raw.indexOf('/')
        if (slashIndex <= 0) {
            return raw == packageName
        }
        val componentPkg = raw.substring(0, slashIndex)
        if (componentPkg != packageName) return false
        val componentCls = raw.substring(slashIndex + 1)
        val shortName = ".${serviceClassName.substringAfterLast('.')}"
        return componentCls == serviceClassName ||
            componentCls == shortName ||
            componentCls == serviceClassName.substringAfterLast('.')
    }
}
