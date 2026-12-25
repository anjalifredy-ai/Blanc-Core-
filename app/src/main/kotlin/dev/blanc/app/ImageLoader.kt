package dev.blanc.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Tiny async image loader with a memory cache (mod and pack icons). */
object ImageLoader {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val pool = Executors.newFixedThreadPool(4)

    fun load(activity: Activity, url: String?, view: ImageView) {
        view.setImageDrawable(null)
        view.tag = url
        if (url.isNullOrBlank()) return
        val cached = cache.get(url)
        if (cached != null) {
            view.setImageBitmap(cached)
            return
        }
        pool.execute {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.setRequestProperty("User-Agent", "BlancCore/0.1")
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                if (bmp != null) {
                    cache.put(url, bmp)
                    activity.runOnUiThread { if (view.tag == url) view.setImageBitmap(bmp) }
                }
            } catch (e: Exception) {
                // the icon is optional: ignore download or decode problems
            }
        }
    }
}
