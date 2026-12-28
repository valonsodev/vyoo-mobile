package dev.valonso.vyoo.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.staticCompositionLocalOf
import dev.valonso.vyoo.BuildConfig

/** Whether to show the interface made for a remote control and a screen across the room. */
val LocalIsTv = staticCompositionLocalOf { false }

fun detectIsTv(context: Context): Boolean {
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    if (uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return true
    val packageManager = context.packageManager
    return packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) &&
        !packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
}

/** Builds that aren't for users take this extra to show the TV interface on a phone, or the reverse. */
const val EXTRA_FORCE_TV = "force_tv"

/** The interface [intent] forces, or null to go by the device. */
fun forcedTv(intent: Intent): Boolean? =
    if (BuildConfig.CAN_FORCE_TV && intent.hasExtra(EXTRA_FORCE_TV)) intent.getBooleanExtra(EXTRA_FORCE_TV, false) else null
