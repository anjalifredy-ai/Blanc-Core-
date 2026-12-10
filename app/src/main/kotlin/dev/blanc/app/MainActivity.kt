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
            hint = "Runtime pack manifest URL"
            setText(prefs.getString("runtimeUrl", ""))
        }
        val version = EditText(this).apply {
            hint = "Minecraft version"
            setText(prefs.getString("version", "1.21.1"))
        }
        logView = TextView(this)

        fun save() {
            prefs.edit()
                .putString("runtimeUrl", runtimeUrl.text.toString().trim())
                .putString("version", version.text.toString().trim())
                .apply()
        }

        val installRuntime = Button(this).apply {
            text = "1. Install runtime pack"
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
                        if (d == t || d % 100 == 0) appendLog("$s $d/$t")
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

        val scroll = ScrollView(this).apply { addView(logView) }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
            addView(runtimeUrl)
            addView(version)
            addView(installRuntime)
            addView(installGame)
            addView(play)
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(layout)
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
}
