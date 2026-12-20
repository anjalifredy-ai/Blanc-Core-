package dev.blanc.app

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import dev.blanc.core.BlancLauncher
import dev.blanc.core.LoaderChoice
import dev.blanc.core.account.AccountStore
import dev.blanc.core.launch.GameLauncher
import dev.blanc.core.mods.ModrinthMods
import java.io.File

/**
 * Simple launcher screen (PojavLauncher style): account on top, loader + version + PLAY at the bottom.
 * PLAY installs first when needed (game files, Java, LWJGL, renderer, loader are downloaded automatically).
 * After a game run ends, a summary of the log is shown here (one screenshot / one tap to copy).
 *
 * Note: inside TextView(...).apply { } the name `text` means the TextView's own property, so local
 * variables that hold log text must not be called `text`.
 */
class MainActivity : Activity() {
    private lateinit var launcher: BlancLauncher
    private lateinit var accounts: AccountStore
    private lateinit var prefs: SharedPreferences

    private lateinit var accountSpinner: Spinner
    private lateinit var versionSpinner: Spinner
    private lateinit var loaderSpinner: Spinner
    private lateinit var modsBtn: Button
    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var playBtn: Button

    private var versionIds: List<String> = emptyList()
    private var accountNames: List<String> = emptyList()
    private var launchId: String? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = File(filesDir, "blanc")
        launcher = BlancLauncher(root)
        accounts = AccountStore(File(root, "accounts.json"))
        prefs = getSharedPreferences("blanc", MODE_PRIVATE)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            setPadding(dp(16), dp(28), dp(16), dp(16))
        }

        // ---- header ----
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            TextView(this).apply {
                text = "Blanc Core"
                textSize = 24f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
            },
            LinearLayout.LayoutParams(0, -2, 1f),
        )
        header.addView(Button(this).apply {
            text = "Settings"
            setOnClickListener { showSettings() }
        })
        page.addView(header, LinearLayout.LayoutParams(-1, -2))

        // ---- account card ----
        val accountCard = card()
        accountCard.addView(label("Account"))
        val accountRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        accountSpinner = Spinner(this)
        accountRow.addView(accountSpinner, LinearLayout.LayoutParams(0, -2, 1f))
        accountRow.addView(Button(this).apply {
            text = "+"
            setOnClickListener { showAddAccount() }
        })
        accountRow.addView(Button(this).apply {
            text = "Remove"
            setOnClickListener { removeSelectedAccount() }
        })
        accountCard.addView(accountRow)
        accountCard.addView(label("Offline profile: single player and offline servers.").apply { textSize = 12f })
        page.addView(accountCard, cardParams())

        // ---- status area ----
        statusText = TextView(this).apply {
            text = "Loading versions..."
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        page.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(statusText, LinearLayout.LayoutParams(-1, -2))
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        page.addView(progressBar, LinearLayout.LayoutParams(-1, -2))

        // ---- loader row: loader + mods ----
        val loaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        loaderSpinner = Spinner(this)
        loaderRow.addView(loaderSpinner, LinearLayout.LayoutParams(0, -2, 1f))
        modsBtn = Button(this).apply {
            text = "Mods"
            setOnClickListener { showMods() }
        }
        loaderRow.addView(modsBtn)
        page.addView(loaderRow, LinearLayout.LayoutParams(-1, -2))
        setupLoaderSpinner()

        // ---- bottom bar: version + PLAY ----
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        versionSpinner = Spinner(this)
        bottom.addView(versionSpinner, LinearLayout.LayoutParams(0, -2, 1f))
        playBtn = Button(this).apply {
            text = "PLAY"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(GREEN)
            isEnabled = false
            setOnClickListener { onPlay() }
        }
        bottom.addView(playBtn, LinearLayout.LayoutParams(dp(150), dp(56)))
        page.addView(bottom, LinearLayout.LayoutParams(-1, -2))

        setContentView(page)
        refreshAccounts()
        loadVersions(prefs.getString("version", null))
    }

    override fun onResume() {
        super.onResume()
        showLastRunSummary()
    }

    // ------------------------------------------------------------------ loader + mods

    private fun currentLoader(): LoaderChoice {
        val all = LoaderChoice.values()
        return all.getOrNull(loaderSpinner.selectedItemPosition) ?: LoaderChoice.VANILLA
    }

    private fun setupLoaderSpinner() {
        val all = LoaderChoice.values()
        loaderSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, all.map { it.label }).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        val saved = prefs.getString(PREF_LOADER, LoaderChoice.VANILLA.name)
        loaderSpinner.setSelection(all.indexOfFirst { it.name == saved }.coerceAtLeast(0))
        modsBtn.visibility = if (currentLoader() == LoaderChoice.VANILLA) View.GONE else View.VISIBLE
        loaderSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val loader = currentLoader()
                prefs.edit().putString(PREF_LOADER, loader.name).apply()
                modsBtn.visibility = if (loader == LoaderChoice.VANILLA) View.GONE else View.VISIBLE
                refreshStatus()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun showMods() {
        val items = ModrinthMods.CATALOG
        val chosen = prefs.getString(PREF_MODS, "").orEmpty().split(',').toSet()
        val checked = BooleanArray(items.size) { items[it].slug in chosen }
        AlertDialog.Builder(this)
            .setTitle("Mods for ${currentLoader().label}")
            .setMultiChoiceItems(items.map { it.title }.toTypedArray(), checked) { _, i, isChecked -> checked[i] = isChecked }
            .setPositiveButton("Save & download") { _, _ ->
                val slugs = items.filterIndexed { i, _ -> checked[i] }.map { it.slug }
                prefs.edit().putString(PREF_MODS, slugs.joinToString(",")).apply()
                downloadMods(slugs)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun downloadMods(slugs: List<String>) {
        val mc = selected() ?: return
        val loader = currentLoader()
        if (loader == LoaderChoice.VANILLA || busy) return
        busy = true
        statusText.text = "Downloading mods..."
        Thread {
            val msg = try {
                val log = StringBuilder()
                val files = ModrinthMods().install(
                    mc, loader.modrinthLoaders, slugs, File(filesDir, "blanc/game/mods"),
                ) { log.appendLine(it) }
                "Mods installed: ${files.size}/${slugs.size}\n$log"
            } catch (t: Throwable) {
                "Mods failed: ${t.message}"
            }
            runOnUiThread {
                busy = false
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                refreshStatus()
            }
        }.start()
    }

    // ------------------------------------------------------------------ last run summary

    /** After the game process ended, show what the log says (once per run). */
    private fun showLastRunSummary() {
        val f = GameLauncher.logFile(launcher.layout)
        if (!f.isFile) return
        if (f.lastModified() <= prefs.getLong(PREF_LOG_SEEN, 0L)) return
        val logText = f.readText()
        val ended = logText.contains("Game process ended") ||
            logText.contains("game exited") ||
            logText.contains("launch failed")
        if (!ended) return
        prefs.edit().putLong(PREF_LOG_SEEN, f.lastModified()).apply()

        val mgLog = Diagnostics.mobileGluesLog(filesDir)
        val summary = Diagnostics.summary(logText, mgLog)
        val view = TextView(this)
        view.text = summary
        view.setTextIsSelectable(true)
        view.textSize = 12f
        view.setPadding(dp(14), dp(10), dp(14), dp(10))

        val scroll = ScrollView(this)
        scroll.addView(view)
        AlertDialog.Builder(this)
            .setTitle("Last run ended")
            .setView(scroll)
            .setPositiveButton("Copy full log") { _, _ ->
                val full = logText + (if (mgLog.isNotBlank()) "\n--- MobileGlues log ---\n$mgLog" else "")
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("blanc-log", full))
                Toast.makeText(this, "Log copied. Paste it in the chat.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    // ------------------------------------------------------------------ accounts

    private fun refreshAccounts() {
        val data = accounts.load()
        accountNames = data.accounts.map { it.name }
        val names = if (accountNames.isEmpty()) listOf("(no account - tap +)") else accountNames
        accountSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, names).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        val sel = accountNames.indexOf(data.selected)
        if (sel >= 0) accountSpinner.setSelection(sel)
        accountSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                accountNames.getOrNull(pos)?.let { accounts.select(it) }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun showAddAccount() {
        val input = EditText(this)
        input.hint = "Username (3-16 letters, digits, _)"
        input.setSingleLine()
        AlertDialog.Builder(this)
            .setTitle("New offline account")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                try {
                    accounts.addOffline(input.text.toString())
                    refreshAccounts()
                } catch (e: IllegalArgumentException) {
                    Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun removeSelectedAccount() {
        val name = accountNames.getOrNull(accountSpinner.selectedItemPosition) ?: return
        AlertDialog.Builder(this)
            .setTitle("Remove $name?")
            .setPositiveButton("Remove") { _, _ ->
                accounts.remove(name)
                refreshAccounts()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ------------------------------------------------------------------ versions

    private fun loadVersions(preferred: String?) {
        Thread {
            try {
                val ids = launcher.releases().map { it.id }
                runOnUiThread {
                    versionIds = ids
                    versionSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, ids).also {
                        it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                    }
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
                runOnUiThread { statusText.text = "Cannot load versions (no internet?)\n${t.message}" }
            }
        }.start()
    }

    private fun selected(): String? = versionIds.getOrNull(versionSpinner.selectedItemPosition)

    private fun refreshStatus() {
        val mc = selected() ?: return
        val loader = currentLoader()
        Thread {
            val id = launcher.installedLaunchId(mc, loader)
            runOnUiThread {
                if (busy) return@runOnUiThread
                launchId = id
                val what = if (loader == LoaderChoice.VANILLA) mc else "$mc + ${loader.label}"
                statusText.text = if (id != null) "$what is ready" else "$what will be downloaded on first play"
                playBtn.text = if (id != null) "PLAY" else "INSTALL"
                playBtn.isEnabled = true
            }
        }.start()
    }

    // ------------------------------------------------------------------ play

    private fun onPlay() {
        val mc = selected() ?: return
        if (busy) return
        if (accounts.selectedAccount() == null) {
            Toast.makeText(this, "Add an account first", Toast.LENGTH_SHORT).show()
            showAddAccount()
            return
        }
        prefs.edit().putString("version", mc).apply()
        val id = launchId
        if (id != null) startGame(id) else install(mc, currentLoader())
    }

    private fun install(mc: String, loader: LoaderChoice) {
        busy = true
        playBtn.isEnabled = false
        Thread {
            var installedId: String? = null
            try {
                installedId = launcher.install(mc, loader) { stage, done, total ->
                    if (done == total || done % 25 == 0) {
                        runOnUiThread {
                            progressBar.max = total
                            progressBar.progress = done
                            statusText.text = "$mc: $stage $done/$total"
                        }
                    }
                }
            } catch (t: Throwable) {
                runOnUiThread { statusText.text = "Install failed: ${t.message}" }
            } finally {
                runOnUiThread {
                    busy = false
                    progressBar.progress = 0
                    playBtn.isEnabled = true
                }
            }
            val id = installedId
            if (id != null) {
                launchId = id
                runOnUiThread { startGame(id) }
            }
        }.start()
    }

    private fun startGame(id: String) {
        startActivity(Intent(this, GameActivity::class.java).putExtra("version", id))
    }

    // ------------------------------------------------------------------ settings

    private fun showSettings() {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val totalMb = (mem.totalMem / (1024 * 1024)).toInt()
        val maxRam = ((totalMb / 2) / 128 * 128).coerceAtLeast(MIN_RAM)
        val steps = (maxRam - MIN_RAM) / 128
        val current = prefs.getInt(PREF_RAM, 0).let { if (it == 0) 0 else it.coerceIn(MIN_RAM, maxRam) }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        val ramText = TextView(this)
        val seek = SeekBar(this).apply {
            max = steps
            progress = if (current == 0) steps / 2 else (current - MIN_RAM) / 128
        }
        fun update() {
            ramText.text = "Game memory: ${MIN_RAM + seek.progress * 128} MB (device RAM $totalMb MB)"
        }
        update()
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) = update()
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        box.addView(ramText)
        box.addView(seek)
        box.addView(Button(this).apply {
            text = "Test native engine"
            setOnClickListener {
                try {
                    PojavRuntime.loadNative()
                    Toast.makeText(this@MainActivity, "libpojavexec loaded OK", Toast.LENGTH_LONG).show()
                } catch (t: Throwable) {
                    Toast.makeText(this@MainActivity, "Engine failed: $t", Toast.LENGTH_LONG).show()
                }
            }
        })
        box.addView(Button(this).apply {
            text = "Show last game log"
            setOnClickListener { showLog() }
        })

        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                prefs.edit().putInt(PREF_RAM, MIN_RAM + seek.progress * 128).apply()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showLog() {
        val f = GameLauncher.logFile(launcher.layout)
        val content = if (f.exists()) f.readText().takeLast(12000) else "(no game log yet)"
        val view = TextView(this)
        view.text = content.ifBlank { "(log is empty)" }
        view.setTextIsSelectable(true)
        view.textSize = 11f
        view.setPadding(dp(12), dp(12), dp(12), dp(12))
        val scroll = ScrollView(this)
        scroll.addView(view)
        AlertDialog.Builder(this)
            .setTitle("Game log")
            .setView(scroll)
            .setPositiveButton("Close", null)
            .show()
    }

    // ------------------------------------------------------------------ small helpers

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(CARD)
        setPadding(dp(14), dp(12), dp(14), dp(12))
    }

    private fun cardParams() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) }

    private fun label(t: String) = TextView(this).apply {
        text = t
        setTextColor(Color.LTGRAY)
    }

    companion object {
        const val PREF_RAM = "ram_mb"
        private const val PREF_LOG_SEEN = "log_seen"
        private const val PREF_LOADER = "loader"
        private const val PREF_MODS = "mods"
        private const val MIN_RAM = 768
        private val BG = Color.parseColor("#14161A")
        private val CARD = Color.parseColor("#1E2128")
        private val GREEN = Color.parseColor("#2E9E4F")
    }
}
