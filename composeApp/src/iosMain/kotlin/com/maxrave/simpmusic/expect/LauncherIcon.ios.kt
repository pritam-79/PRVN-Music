package com.maxrave.simpmusic.expect

import com.maxrave.simpmusic.model.AppLogos

private var activeIosLogoId: String = AppLogos.DEFAULT_LOGO_ID

actual fun setLauncherIcon(logoId: String): Boolean {
    activeIosLogoId = AppLogos.migrateId(logoId)
    return true
}

actual fun getActiveLauncherIcon(): String = activeIosLogoId
