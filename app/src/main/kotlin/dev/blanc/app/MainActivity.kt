package dev.blanc.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.blanc.core.BlancCore
import dev.blanc.core.launch.GameLauncher
import dev.blanc.core.runtime.RuntimeLayout
import dev.blanc.core.runtime.RuntimePackManager
import java.io.File

/** Bare-bones test harness. The real launcher UI comes in phase 3. */
class MainActivity : Activity() {
    private lateinit var logView: TextView
    private val root by lazy { File(filesDir, "blanc") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("blanc", Context.MODE_PRIVATE)

        val runtimeUrl = EditText(this).apply {
            hint = "Runtime pack manifest URL (optional)"
            setText(prefs.getString("runtimeUrl", ""))
        }
        val version = EditText(this).apply {
            hint = "Minecraft version"
            setText(prefs.getString("version", "1.21.1"))
        }
        logView = TextView(this).apply { setTextIsSelectable(true) }

        fun save() {
            prefs.edit()
                .putString("runtimeUrl", runtimeUrl.text.toString().trim())
                .putString("version", version.text.toString().trim())
                .apply()
        }

        val pickRuntime = Button(this).apply {
            text = "1. Pick Java runtime file from phone (.tar.xz)"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*")
                @Suppress("DEPRECATION")
                startActivityForResult(intent, PICK_RUNTIME)
            }
        }
        val installBundled = Button(this).apply {
            text = "1a. Install bundled runtime (from app)"
            setOnClickListener { runTask("bundled runtime") { installBundledRuntime() } }
        }
        val installRuntime = Button(this).apply {
            text = "1b. Install runtime from URL"
            setOnClickListener {
                save()
                runTask("runtime") {
                    RuntimePackManager(RuntimeLayout(root)).install(runtimeUrl.text.toString().trim()) { s, d, t ->
                        if (d == t) appendLog("$s $d/$t")
                    }
                }
            }
        }
        val installGame = Button(this).apply {
            text = "2. Install game"
            setOnClickListener {
                save()
                runTask("game") {
                    BlancCore(root).install(version.text.toString().trim()) { s, d, t ->
                        if (d == t || d % 500 == 0) appendLog("$s $d/$t")
                    }
                }
            }
        }
        val play = Button(this).apply {
            text = "3. Play"
            setOnClickListener {
                save()
                startActivity(
                    Intent(this@MainActivity, GameActivity::class.java)
                        .putExtra("version", version.text.toString().trim()),
                )
            }
        }
        val showLog = Button(this).apply {
            text = "4. Show last game log"
            setOnClickListener {
                val f = GameLauncher.logFile(RuntimeLayout(root))
                val text = if (f.exists()) f.readText().takeLast(8000) else "(no game log yet)"
                logView.append("--- game log ---\n$text\n")
            }
        }
        val status = Button(this).apply {
            text = "5. Show installed Java"
            setOnClickListener {
                val layout = RuntimeLayout(root)
                logView.append("installed Java versions: ${layout.installedMajors()}\n")
            }
        }

        val scroll = ScrollView(this).apply { addView(logView) }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
            addView(runtimeUrl)
            addView(version)
            addView(pickRuntime)
            addView(installBundled)
            addView(installRuntime)
            addView(installGame)
            addView(play)
            addView(showLog)
            addView(status)
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(layout)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_RUNTIME || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        runTask("runtime file") {
            val tmp = File(cacheDir, "picked-runtime.pack")
            val input = contentResolver.openInputStream(uri) ?: error("Cannot open the chosen file")
            input.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            try {
                val major = RuntimePackManager(RuntimeLayout(root)).installJreArchive(tmp)
                appendLog("installed Java $major")
            } finally {
                tmp.delete()
            }
        }
    }

    /**
     * Installs JRE archives shipped inside the APK: app/src/main/assets/runtime/jre17-android-arm64_tar.xz etc.
     * Only arm64 archives are used; the Java major is read from the file name (jre<major>-...).
     */
    private fun installBundledRuntime() {
        val names = assets.list("runtime").orEmpty().filter { it.startsWith("jre") && it.contains("arm64") }
        check(names.isNotEmpty()) { "No jre*-arm64 archive found in app assets/runtime" }
        val mgr = RuntimePackManager(RuntimeLayout(root))
        for (n in names) {
            val major = Regex("jre(\\d+)-").find(n)?.groupValues?.get(1) ?: continue
            val tmp = File(cacheDir, n)
            assets.open("runtime/$n").use { input -> tmp.outputStream().use { input.copyTo(it) } }
            mgr.installArchive(tmp, "java-$major")
            tmp.delete()
            appendLog("installed java-$major from $n")
        }
    }

    private fun runTask(name: String, block: () -> Unit) {
        Thread {
            appendLog("$name: started")
            try {
                block()
                appendLog("$name: done")
            } catch (t: Throwable) {
                appendLog("$name: FAILED ${t.message}")
            }
        }.start()
    }

    private fun appendLog(msg: String) = runOnUiThread { logView.append(msg + "\n") }

    private companion object {
        const val PICK_RUNTIME = 1001
    }
}
