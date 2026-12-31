package com.ujwal.focusgram.core.utils

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.ujwal.focusgram.MainActivity
import com.ujwal.focusgram.R

/**
 * Switches launcher icons dynamically via [PackageManager.setComponentEnabledSetting]
 * on manifest `<activity-alias>` entries.
 *
 * Uses [PackageManager.DONT_KILL_APP] to avoid killing the process during component state changes.
 */
object AppIconManager {
    private const val TAG = "AppIconManager"

    data class IconOption(
        val id: String,
        val aliasSuffix: String,
        val displayName: String,
        val subtitle: String,
        val category: String,
        @DrawableRes val iconRes: Int
    ) {
        companion object {
            val DEFAULT = IconOption(
                id = "default",
                aliasSuffix = "MainActivityDefault",
                displayName = "FocusGram Classic",
                subtitle = "Signature focus gradient on dark",
                category = "Core",
                iconRes = R.mipmap.ic_launcher
            )
            val ABSTRACT = IconOption(
                id = "abstract",
                aliasSuffix = "MainActivityAbstract",
                displayName = "Abstract Art",
                subtitle = "Geometric gradient art redesign",
                category = "Redesigns",
                iconRes = R.mipmap.ic_launcher_abstract
            )
            val FOREST = IconOption(
                id = "forest",
                aliasSuffix = "MainActivityForest",
                displayName = "Forest Nature",
                subtitle = "Earthy organic botanical tones",
                category = "Redesigns",
                iconRes = R.mipmap.ic_launcher_forest
            )
            val GOLDEN = IconOption(
                id = "golden",
                aliasSuffix = "MainActivityGolden",
                displayName = "Golden Luxury",
                subtitle = "Deep gold emblem on obsidian",
                category = "Redesigns",
                iconRes = R.mipmap.ic_launcher_golden
            )
            val METAL = IconOption(
                id = "metal",
                aliasSuffix = "MainActivityMetal",
                displayName = "Titanium Metal",
                subtitle = "Brushed industrial steel & chrome",
                category = "Redesigns",
                iconRes = R.mipmap.ic_launcher_metal
            )
            val SCRIBBLE = IconOption(
                id = "scribble",
                aliasSuffix = "MainActivityScribble",
                displayName = "Scribble Sketch",
                subtitle = "Handcrafted playful illustration",
                category = "Redesigns",
                iconRes = R.mipmap.ic_launcher_scribble
            )

            private val baseRedesignOptions = listOf(
                ABSTRACT,
                FOREST,
                GOLDEN,
                METAL,
                SCRIBBLE
            )

            fun values(): Array<IconOption> {
                return (
                    listOf(DEFAULT) +
                        FlavorIconCatalog.coreOptions +
                        FlavorIconCatalog.redesignOptions +
                        baseRedesignOptions +
                        FlavorIconCatalog.originalOptions
                    ).toTypedArray()
            }

            fun fromId(id: String): IconOption {
                return values().firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DEFAULT
            }
        }
    }

    /**
     * Activates the selected launcher alias and deactivates all others.
     * Also updates the running Activity's [ActivityManager.TaskDescription] for the Recents screen.
     */
    fun setAppIcon(context: Context, iconId: String) {
        val targetOption = IconOption.fromId(iconId)
        val packageManager = context.packageManager
        val packageName = context.packageName

        Log.i(TAG, "Switching app icon to: ${targetOption.displayName} (${targetOption.aliasSuffix})")

        fun enableComponent(suffix: String, enable: Boolean) {
            val state = if (enable) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val names = listOf(
                ComponentName(packageName, "com.ujwal.focusgram.$suffix"),
                ComponentName(packageName, "$packageName.$suffix")
            )
            for (comp in names) {
                try {
                    packageManager.setComponentEnabledSetting(comp, state, PackageManager.DONT_KILL_APP)
                } catch (_: Exception) {}
            }
        }

        enableComponent(targetOption.aliasSuffix, true)

        for (option in IconOption.values()) {
            if (option == targetOption) continue
            enableComponent(option.aliasSuffix, false)
        }

        if (context is Activity) {
            applyTaskDescription(context, iconId)
        }
    }

    /**
     * Repairs launcher component state after an upgrade or flavor switch (e.g. from standard
     * to fdroid) that removed the previously enabled `<activity-alias>` while `.MainActivityDefault`
     * remained disabled in Android's PackageManager state.
     *
     * @return `true` if the saved [savedIconId] was missing or no launcher alias was enabled and
     *         the icon was reset to [IconOption.DEFAULT].
     */
    fun ensureValidLauncherIcon(context: Context, savedIconId: String): Boolean {
        val packageManager = context.packageManager
        val packageName = context.packageName
        val validOptions = IconOption.values()
        val savedExists = validOptions.any { it.id.equals(savedIconId, ignoreCase = true) }

        val hasEnabledAlias = validOptions.any { option ->
            val candidates = listOf(
                ComponentName(packageName, "com.ujwal.focusgram.${option.aliasSuffix}"),
                ComponentName(packageName, "$packageName.${option.aliasSuffix}")
            ).distinct()
            candidates.any { comp ->
                try {
                    val state = packageManager.getComponentEnabledSetting(comp)
                    if (option == IconOption.DEFAULT) {
                        state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                            state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                    } else {
                        state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    }
                } catch (_: Exception) {
                    false
                }
            }
        }

        if (!savedExists || !hasEnabledAlias) {
            Log.w(TAG, "Launcher icon state invalid (savedIconId=$savedIconId, savedExists=$savedExists, hasEnabledAlias=$hasEnabledAlias); resetting to default.")
            setAppIcon(context, IconOption.DEFAULT.id)
            return true
        }
        return false
    }

    /**
     * Updates the Activity's TaskDescription so the Recents / Multitasking overview screen
     * reflects the exact chosen icon and label immediately.
     */
    fun applyTaskDescription(activity: Activity, iconId: String) {
        try {
            val option = IconOption.fromId(iconId)
            val label = activity.getString(R.string.app_name)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val taskDesc = ActivityManager.TaskDescription.Builder()
                    .setLabel(label)
                    .setIcon(option.iconRes)
                    .build()
                activity.setTaskDescription(taskDesc)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                val taskDesc = ActivityManager.TaskDescription(label, option.iconRes)
                activity.setTaskDescription(taskDesc)
            } else {
                val bmp = BitmapFactory.decodeResource(activity.resources, option.iconRes)
                @Suppress("DEPRECATION")
                val taskDesc = ActivityManager.TaskDescription(label, bmp)
                activity.setTaskDescription(taskDesc)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed applying TaskDescription for Recents screen: ${e.message}")
        }
    }

    /**
     * Pins a custom home screen shortcut with a user-provided or dynamically downloaded bitmap.
     * Uses ShortcutManagerCompat to support pinning on supported Android launchers.
     */
    fun pinCustomShortcut(context: Context, bitmap: Bitmap, label: String = "Instagram"): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            Log.w(TAG, "Pin shortcut is not supported by current launcher")
            return false
        }

        return try {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }

            val iconCompat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                IconCompat.createWithAdaptiveBitmap(bitmap)
            } else {
                IconCompat.createWithBitmap(bitmap)
            }

            val shortcutId = "focusgram_icon_${System.currentTimeMillis()}"
            val shortcut = ShortcutInfoCompat.Builder(context, shortcutId)
                .setShortLabel(label)
                .setIcon(iconCompat)
                .setIntent(launchIntent)
                .build()

            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to pin custom shortcut: ${e.message}", e)
            false
        }
    }

    private val iconCache = mutableMapOf<Int, Bitmap>()

    /**
     * Safely rasterizes any Android drawable (AdaptiveIconDrawable, VectorDrawable, BitmapDrawable)
     * onto an in-memory ARGB_8888 Bitmap for Compose rendering without crashing on adaptive icons.
     */
    fun getIconBitmap(context: Context, @DrawableRes resId: Int): Bitmap? {
        iconCache[resId]?.let { return it }
        return try {
            val drawable = androidx.core.content.ContextCompat.getDrawable(context, resId) ?: return null
            val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 192
            val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 192
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            iconCache[resId] = bitmap
            bitmap
        } catch (e: Exception) {
            Log.e(TAG, "Failed creating icon bitmap for resId $resId: ${e.message}", e)
            null
        }
    }
}
