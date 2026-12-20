package it.dd.watermark.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

object SystemHelpers {
    fun requestedPermissions(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= 33) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.POST_NOTIFICATIONS)
        } else add(Manifest.permission.READ_EXTERNAL_STORAGE)
        if (Build.VERSION.SDK_INT >= 34) add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        add(Manifest.permission.ACCESS_MEDIA_LOCATION)
    }.toTypedArray()

    private fun granted(ctx: Context, p: String) =
        ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    fun hasFullMediaAccess(ctx: Context) = if (Build.VERSION.SDK_INT >= 33)
        granted(ctx, Manifest.permission.READ_MEDIA_IMAGES) else granted(ctx, Manifest.permission.READ_EXTERNAL_STORAGE)

    /** Android 14+: l'utente ha concesso solo "Seleziona foto": il monitoraggio non può vedere le nuove foto. */
    fun hasPartialAccess(ctx: Context) = Build.VERSION.SDK_INT >= 34 && !hasFullMediaAccess(ctx) &&
        granted(ctx, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    fun hasLocationAccess(ctx: Context) = granted(ctx, Manifest.permission.ACCESS_MEDIA_LOCATION)

    fun hasNotifications(ctx: Context) =
        Build.VERSION.SDK_INT < 33 || granted(ctx, Manifest.permission.POST_NOTIFICATIONS)

    fun ignoringBatteryOptimizations(ctx: Context) =
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    fun isXiaomi() = Build.MANUFACTURER.equals("Xiaomi", true) || Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco")

    fun appDetails(ctx: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", ctx.packageName, null))

    fun requestIgnoreBattery(ctx: Context) = launch(ctx,
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")),
        appDetails(ctx))

    /** Schermata HyperOS/MIUI "Avvio automatico"; se non esiste si apre la scheda dell'app. */
    fun openAutostart(ctx: Context) = launch(ctx,
        Intent().setComponent(ComponentName("com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity")),
        appDetails(ctx))

    /** Schermata HyperOS "Risparmio batteria" dell'app (impostare "Nessuna restrizione"). */
    fun openXiaomiBatterySaver(ctx: Context) = launch(ctx,
        Intent().setComponent(ComponentName("com.miui.powerkeeper",
            "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
            .putExtra("package_name", ctx.packageName)
            .putExtra("package_label", "DCD Watermark"),
        appDetails(ctx))

    /** Impostazione "Installa app sconosciute" per questa app (necessaria per gli aggiornamenti). */
    fun openInstallPermission(ctx: Context) = launch(ctx,
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")),
        appDetails(ctx))

    private fun launch(ctx: Context, vararg intents: Intent): Boolean {
        for (i in intents) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }
}
