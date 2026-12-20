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
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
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
 * Launcher screen: account card, loader buttons, mods, version + PLAY.
 * PLAY installs first when needed (game files, Java, LWJGL, renderer, loader are downloaded automatically).
 * After a game run ends, a summary of the log is shown here (one screenshot / one tap to copy).
 *
 * Note: inside TextView(...).apply { } the name `text` means the TextView's own property, so local
 * variables that hold log text must not be called `text`.
 */
class MainActivity : Activity() {
    private class ChipSpec(val label: String, val loader: LoaderChoice?)

    private lateinit var launcher: BlancLauncher
    private lateinit var accounts: AccountStore
    private lateinit var prefs: SharedPreferences

    private lateinit var accountSpinner: Spinner
    private lateinit var avatar: TextView
    private lateinit var versionSpinner: Spinner
    private lateinit var modsCard: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var playBtn: Button

    private val chips = ArrayList<Pair<ChipSpec, Button>>()
    private var loader = LoaderChoice.VANILLA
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
                textSize = 26f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
            },
            LinearLayout.LayoutParams(0, -2, 1f),
        )
        header.addView(flatButton("Settings") { showSettings() })
        page.addView(header, LinearLayout.LayoutParams(-1, -2))

        // ---- account card ----
        val accountCard = card()
        val accountRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        avatar = TextView(this).apply {
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ACCENT)
            }
        }
        accountRow.addView(avatar, LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(12) })
        accountSpinner = Spinner(this)
        accountRow.addView(accountSpinner, LinearLayout.LayoutParams(0, -2, 1f))
        accountRow.addView(flatButton("+") { showAddAccount() })
        accountRow.addView(flatButton("Remove") { removeSelectedAccount() })
        accountCard.addView(accountRow)
        accountCard.addView(label("Offline profile: single player and offline servers.").apply { textSize = 12f })
        page.addView(accountCard, cardParams())

        // ---- loader buttons ----
        page.addView(label("Mod loader").apply { setPadding(dp(4), dp(18), 0, dp(6)) })
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val specs = listOf(
            ChipSpec("Vanilla", LoaderChoice.VANILLA),
            ChipSpec("Fabric", LoaderChoice.FABRIC),
            ChipSpec("Quilt", LoaderChoice.QUILT),
            ChipSpec("Forge (soon)", null),
            ChipSpec("NeoForge (soon)", null),
        )
        for (spec in specs) {
            val b = Button(this)
            b.text = spec.label
            b.setAllCaps(false)
            b.textSize = 14f
            b.minWidth = 0
            b.minimumWidth = 0
            b.setPadding(dp(16), 0, dp(16), 0)
            b.setOnClickListener {
                val l = spec.loader
                if (l == null) {
                    Toast.makeText(this, "${spec.label.substringBefore(' ')} is coming soon", Toast.LENGTH_SHORT).show()
                } else {
                    selectLoader(l)
                }
            }
            chips.add(spec to b)
            chipRow.addView(b, LinearLayout.LayoutParams(-2, dp(42)).apply { rightMargin = dp(8) })
        }
        val chipScroll = HorizontalScrollView(this)
        chipScroll.isHorizontalScrollBarEnabled = false
        chipScroll.addView(chipRow)
        page.addView(chipScroll, LinearLayout.LayoutParams(-1, -2))

        // ---- mods card (Fabric / Quilt) ----
        modsCard = card()
        modsCard.addView(label("Mods"))
        val modsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        modsRow.addView(
            solidButton("\u26A1 FPS pack", ACCENT, Color.BLACK) { installFpsPack() },
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(8) },
        )
        modsRow.addView(
            solidButton("Choose mods", CARD_LIGHT, Color.WHITE) { showMods() },
            LinearLayout.LayoutParams(0, dp(44), 1f),
        )
        modsCard.addView(modsRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        modsCard.addView(label("FPS pack = Fabric API + Lithium + FerriteCore (safe on phones).").apply { textSize = 12f })
        page.addView(modsCard, cardParams())

        // ---- status area ----
        statusText = TextView(this).apply {
            text = "Loading versions..."
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        page.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(statusText, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        page.addView(progressBar, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        // ---- bottom bar: version + PLAY ----
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val versionBox = LinearLayout(this).apply {
            background = rounded(CARD, 12)
            setPadding(dp(8), 0, dp(8), 0)
        }
        versionSpinner = Spinner(this)
        versionBox.addView(versionSpinner, LinearLayout.LayoutParams(-1, dp(56)))
        bottom.addView(versionBox, LinearLayout.LayoutParams(0, dp(56), 1f).apply { rightMargin = dp(10) })
        playBtn = solidButton("PLAY", ACCENT, Color.BLACK) { onPlay() }
        playBtn.textSize = 20f
        playBtn.isEnabled = false
        bottom.addView(playBtn, LinearLayout.LayoutParams(dp(150), dp(56)))
        page.addView(bottom, LinearLayout.LayoutParams(-1, -2))

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(BG)
        scroll.isFillViewport = true
        scroll.addView(page, ScrollView.LayoutParams(-1, -1))
        setContentView(scroll)

        val saved = prefs.getString(PREF_LOADER, LoaderChoice.VANILLA.name)
        loader = LoaderChoice.values().firstOrNull { it.name == saved } ?: LoaderChoice.VANILLA
        styleLoaderUi()
        refreshAccounts()
        loadVersions(prefs.getString("version", null))
    }

    override fun onResume() {
        super.onResume()
        showLastRunSummary()
    }

    // ------------------------------------------------------------------ loader + mods

    private fun selectLoader(l: LoaderChoice) {
        loader = l
        prefs.edit().putString(PREF_LOADER, l.name).apply()
        styleLoaderUi()
        refreshStatus()
    }

    /** Colors the loader buttons and shows the mods card only for Fabric / Quilt. */
    private fun styleLoaderUi() {
        for ((spec, button) in chips) {
            val available = spec.loader != null
            val active = spec.loader == loader
            button.background = rounded(if (active) ACCENT else CARD, 21, if (active) null else CARD_LIGHT)
            button.setTextColor(if (active) Color.BLACK else if (available) Color.WHITE else Color.GRAY)
        }
        modsCard.visibility = if (loader == LoaderChoice.VANILLA) View.GONE else View.VISIBLE
    }

    private fun installFpsPack() {
        val slugs = listOf("fabric-api", "lithium", "ferrite-core")
        prefs.edit().putString(PREF_MODS, slugs.joinToString(",")).apply()
        downloadMods(slugs)
    }

    private fun showMods() {
        val items = ModrinthMods.CATALOG
        val chosen = prefs.getString(PREF_MODS, "").orEmpty().split(',').toSet()
        val checked = BooleanArray(items.size) { items[it].slug in chosen }
        AlertDialog.Builder(this)
            .setTitle("Mods for ${loader.label}")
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
        val current = loader
        if (current == LoaderChoice.VANILLA || busy) return
        busy = true
        statusText.text = "Downloading mods..."
        Thread {
            val msg = try {
                val log = StringBuilder()
                val files = ModrinthMods().install(
                    mc, current.modrinthLoaders, slugs, File(filesDir, "blanc/game/mods"),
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
        updateAvatar()
        accountSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                accountNames.getOrNull(pos)?.let { accounts.select(it) }
                updateAvatar()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun updateAvatar() {
        val name = accountNames.getOrNull(accountSpinner.selectedItemPosition)
        avatar.text = if (name.isNullOrEmpty()) "?" else name.substring(0, 1).uppercase()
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
        val current = loader
        Thread {
            val id = launcher.installedLaunchId(mc, current)
            runOnUiThread {
                if (busy) return@runOnUiThread
                launchId = id
                val what = if (current == LoaderChoice.VANILLA) mc else "$mc + ${current.label}"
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
        if (id != null) startGame(id) else install(mc, loader)
    }

    private fun install(mc: String, chosen: LoaderChoice) {
        busy = true
        playBtn.isEnabled = false
        Thread {
            var installedId: String? = null
            try {
                installedId = launcher.install(mc, chosen) { stage, done, total ->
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

    private fun rounded(color: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radiusDp).toFloat()
        if (strokeColor != null) d.setStroke(dp(1), strokeColor)
        return d
    }

    private fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = rounded(CARD, 16)
        c.setPadding(dp(14), dp(12), dp(14), dp(12))
        return c
    }

    private fun cardParams() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }

    private fun label(t: String): TextView {
        val v = TextView(this)
        v.text = t
        v.setTextColor(MUTED)
        return v
    }

    /** Button with a flat transparent look (header actions). */
    private fun flatButton(t: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.setAllCaps(false)
        b.setTextColor(ACCENT)
        b.setBackgroundColor(Color.TRANSPARENT)
        b.setOnClickListener { onClick() }
        return b
    }

    /** Rounded filled button. */
    private fun solidButton(t: String, fillColor: Int, textColor: Int, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.setAllCaps(false)
        b.setTextColor(textColor)
        b.setTypeface(b.typeface, Typeface.BOLD)
        b.background = rounded(fillColor, 14)
        b.setOnClickListener { onClick() }
        return b
    }

    companion object {
        const val PREF_RAM = "ram_mb"
        private const val PREF_LOG_SEEN = "log_seen"
        private const val PREF_LOADER = "loader"
        private const val PREF_MODS = "mods"
        private const val MIN_RAM = 768
        private val BG = Color.parseColor("#0F1115")
        private val CARD = Color.parseColor("#1A1D24")
        private val CARD_LIGHT = Color.parseColor("#2A2F3A")
        private val ACCENT = Color.parseColor("#3DDC84")
        private val MUTED = Color.parseColor("#9AA3AF")
    }
}
