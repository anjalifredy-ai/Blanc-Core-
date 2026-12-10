package dev.blanc.core.net

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

class Downloader(private val http: OkHttpClient = OkHttpClient()) {

    fun getString(url: String): String {
        http.newCall(request(url)).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code} for $url" }
            return r.body!!.string()
        }
    }

    /** Downloads to [dest]. Skips if it already exists and (when given) the SHA-1 matches. */
    fun download(url: String, dest: File, sha1: String? = null, overwrite: Boolean = false) {
        if (!overwrite && dest.exists() && (sha1 == null || sha1Of(dest).equals(sha1, ignoreCase = true))) return
        dest.parentFile?.mkdirs()
        val tmp = File(dest.path + ".part")
        http.newCall(request(url)).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code} for $url" }
            r.body!!.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
        }
        if (sha1 != null) {
            check(sha1Of(tmp).equals(sha1, ignoreCase = true)) { "SHA-1 mismatch for $url" }
        }
        if (dest.exists()) dest.delete()
        check(tmp.renameTo(dest)) { "Cannot move ${tmp.path} to ${dest.path}" }
    }

    private fun request(url: String) =
        Request.Builder().url(url).header("User-Agent", "BlancCore/0.1").build()

    companion object {
        fun sha1Of(file: File): String {
            val md = MessageDigest.getInstance("SHA-1")
            file.inputStream().use { s ->
                val buf = ByteArray(65536)
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
