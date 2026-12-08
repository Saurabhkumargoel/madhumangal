package com.madhumangal.ui.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast

/**
 * Centralized 1-tap permission launcher / system settings opener used by both
 * [PermissionsQuickSettingsSheet], [PrivacyPermissionsHubScreen], and [FirstLaunchSetupScreen].
 */
object PermissionActionHelper {

    fun runtimePermissionsFor(ids: Set<AppPermissionId>): Array<String> {
        val perms = mutableListOf<String>()
        if (AppPermissionId.MICROPHONE in ids) {
            perms.add(Manifest.permission.RECORD_AUDIO)
        }
        if (AppPermissionId.NOTIFICATIONS in ids && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (AppPermissionId.CALENDAR in ids) {
            perms.add(Manifest.permission.READ_CALENDAR)
            perms.add(Manifest.permission.WRITE_CALENDAR)
        }
        return perms.toTypedArray()
    }

    fun launchSingleGrant(
        context: Context,
        id: AppPermissionId,
        requestRuntimePermissions: ((Array<String>) -> Unit)? = null
    ) {
        when (id) {
            AppPermissionId.MICROPHONE -> {
                if (requestRuntimePermissions != null) {
                    requestRuntimePermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
                } else {
                    openAppDetailsSettings(context)
                }
            }
            AppPermissionId.DEFAULT_ASSISTANT -> openDefaultAssistantSettings(context)
            AppPermissionId.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && requestRuntimePermissions != null) {
                    requestRuntimePermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                } else {
                    openNotificationSettings(context)
                }
            }
            AppPermissionId.OVERLAY -> openOverlaySettings(context)
            AppPermissionId.BATTERY_UNRESTRICTED -> openBatteryOptimizationSettings(context)
            AppPermissionId.CALENDAR -> {
                if (requestRuntimePermissions != null) {
                    requestRuntimePermissions(
                        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                    )
                } else {
                    openAppDetailsSettings(context)
                }
            }
            AppPermissionId.ACCESSIBILITY_SCAN -> openAccessibilitySettings(context)
        }
    }

    fun openDefaultAssistantSettings(context: Context) {
        val opened = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure {
                Toast.makeText(
                    context,
                    "Open Android Settings > Apps > Default apps > Digital assistant",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun openNotificationSettings(context: Context) {
        val opened = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!opened) openAppDetailsSettings(context)
    }

    fun openOverlaySettings(context: Context) {
        val opened = runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!opened) openAppDetailsSettings(context)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val opened = runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure { openAppDetailsSettings(context) }
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val opened = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!opened) openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
