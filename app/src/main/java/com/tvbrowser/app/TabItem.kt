package com.tvbrowser.app

import android.graphics.Bitmap
import org.mozilla.geckoview.GeckoSession
import java.util.UUID

data class TabItem(
    val id: String = UUID.randomUUID().toString(),
    val session: GeckoSession,
    var title: String = "Nueva pestaña",
    var url: String = "https://www.google.com",
    var preview: Bitmap? = null,
    var canGoBack: Boolean = false,
    var canGoForward: Boolean = false
)
