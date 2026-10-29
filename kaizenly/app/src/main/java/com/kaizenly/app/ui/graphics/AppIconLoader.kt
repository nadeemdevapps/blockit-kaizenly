package com.kaizenly.app.ui.graphics

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/** Small in-memory cache for launcher icons, used by the bag slots. */
object AppIconLoader {
    private val cache = HashMap<String, ImageBitmap?>()

    fun load(context: Context, packageName: String): ImageBitmap? {
        synchronized(cache) {
            if (cache.containsKey(packageName)) return cache[packageName]
        }
        val result = try {
            context.packageManager.getApplicationIcon(packageName)
                .toBitmap(128, 128)
                .asImageBitmap()
        } catch (_: Throwable) {
            null
        }
        synchronized(cache) { cache[packageName] = result }
        return result
    }
}
