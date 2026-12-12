package dev.blanc.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import dev.blanc.core.BlancLauncher
import dev.blanc.core.launch.GameLauncher
import java.io.File

/**
 * Minimal launcher screen: choose a version, Install (downloads game + Java + LWJGL by itself), Play.
 * A nicer UI comes in phase 3.
 */
class MainActivity : Activity() {
    private lateinit var launcher: BlancLauncher
    private lateinit var versionSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var installBtn: Button
    private lateinit var playBtn: Button
    private lateinit var logView: TextView
    private var versionIds: List<String> = emptyList()
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launcher = BlancLauncher(File(filesDir, "blanc"))
        val prefs = getSharedPreferences("blanc", MODE_PRIVATE)

        val title = TextView(this).apply {
            text = "Blanc Core"
            textSize = 26f
        }
        versionSpinner = Spinner(this)
        statusText = TextView(this).apply { text = "Loading versions..." }
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        installBtn = Button(this).apply {
            text = "Install"
            isEnabled = false
            setOnClickListener { install() }
        }
        playBtn = Button(this).apply {
            text = "Play"
            isEnabled = false
            setOnClickListener { play() }
        }
        val selfTestBtn = Button(this).apply {
            text = "Test native engine (libpojavexec)"
            setOnClickListener { selfTest() }
        }
        val logBtn = Button(this).apply {
            text = "Show last game log"
            setOnClickListener {
                val f = GameLauncher.logFile(launcher.layout)
                val text = if (f.exists()) f.readText().takeLast(8000) else "(no game log yet)"
                logView.append("--- game log ---\n$text\n")
            }
        }
        logView = TextView(this).apply { setTextIsSelectable(true) }

        val scroll = ScrollView(this).apply { addView(logView) }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
            addView(title)
            addView(versionSpinner)
            addView(statusText)
            addView(progressBar)
            addView(installBtn)
            addView(playBtn)
            addView(selfTestBtn)
            addView(logBtn)
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(layout)

        loadVersions(prefs.getString("version", null))
    }

    /** Loads libpojavexec into this process: proves the native engine was built and its Java side matches. */
    private fun selfTest() {
        try {
            PojavRuntime.loadNative()
            appendLog("libpojavexec loaded OK")
        } catch (t: Throwable) {
            appendLog("libpojavexec FAILED: $t")
        }
    }

    private fun loadVersions(preferred: String?) {
        Thread {
            try {
                val ids = launcher.releases().map { it.id }
                runOnUiThread {
                    versionIds = ids
                    versionSpinner.adapter =
                        ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, ids)
                    val pref = preferred?.let { ids.indexOf(it) } ?: -1
                    val fallback = ids.indexOf("1.20.1")
                    versionSpinner.setSelection(if (pref >= 0) pref else if (fallback >= 0) fallback else 0)
                    versionSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                            refreshStatus()
                        }

                        override fun onNothingSelected(parent: AdapterView<*>?) {}
                    }
                }
            } catch (t: Throwable) {
                runOnUiThread { statusText.text = "Cannot load versions (no internet?): ${t.message}" }
            }
        }.start()
    }

    private fun selected(): String? = versionIds.getOrNull(versionSpinner.selectedItemPosition)

    private fun refreshStatus() {
        val id = selected() ?: return
        Thread {
            val installed = launcher.isInstalled(id)
            runOnUiThread {
                if (busy) return@runOnUiThread
                statusText.text = if (installed) "$id: installed" else "$id: not installed"
                installBtn.text = if (installed) "Re-check files" else "Install $id"
                installBtn.isEnabled = true
                playBtn.isEnabled = installed
            }
        }.start()
    }

    private fun install() {
        val id = selected() ?: return
        if (busy) return
        busy = true
        installBtn.isEnabled = false
        playBtn.isEnabled = false
        getSharedPreferences("blanc", MODE_PRIVATE).edit().putString("version", id).apply()
        Thread {
            try {
                launcher.install(id) { stage, done, total ->
                    if (done == total || done % 25 == 0) {
                        runOnUiThread {
                            progressBar.max = total
                            progressBar.progress = done
                            statusText.text = "$id: $stage $done/$total"
                        }
                    }
                }
                appendLog("$id installed")
            } catch (t: Throwable) {
                appendLog("Install failed: ${t.message}")
            } finally {
                runOnUiThread {
                    busy = false
                    progressBar.progress = 0
                }
                refreshStatus()
            }
        }.start()
    }

    private fun play() {
        val id = selected() ?: return
        startActivity(Intent(this, GameActivity::class.java).putExtra("version", id))
    }

    private fun appendLog(msg: String) = runOnUiThread { logView.append(msg + "\n") }
}
