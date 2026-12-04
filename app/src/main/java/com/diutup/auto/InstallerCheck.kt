package com.diutup.auto

import android.content.Context
import android.os.Build

/** Android Auto hides navigation-category apps whose recorded installer is not the Play Store. */
object InstallerCheck {
    const val PLAY_STORE = "com.android.vending"

    fun installer(context: Context): String? {
        val pm = context.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { pm.getInstallSourceInfo(context.packageName).installingPackageName }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            runCatching { pm.getInstallerPackageName(context.packageName) }.getOrNull()
        }
    }

    fun isPlayStore(context: Context): Boolean = installer(context) == PLAY_STORE
}
