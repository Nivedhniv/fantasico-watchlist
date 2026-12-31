package com.example.dowatch

import android.content.Context
import android.content.Intent

internal suspend fun Context.detailsIntent(externalKey: String, posterUrl: String?): Intent {
    val dao = (applicationContext as Application).database.showDao()
    val saved = dao.getShowByExternalId(externalKey)
    val target = if (saved == null) details::class.java else usr_details::class.java
    return Intent(this, target).apply {
        putExtra("id", externalKey.substringAfter('_'))
        putExtra("mediaType", externalKey.substringBefore('_'))
        putExtra("poster", posterUrl)
        if (saved != null) putExtra("SHOW_ID", saved.id)
    }
}
