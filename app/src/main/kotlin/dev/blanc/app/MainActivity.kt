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
import android.widget.FrameLayout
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
 * Landscape launcher: sidebar (Home / Mods / Resource packs / Shaders, account, settings) and a
 * content area. Home has loader buttons, version and PLAY; the other pages browse Modrinth.
 * PLAY installs first when needed (game files, Java, LWJGL, renderer, loader are downloaded automatically).
 * After a game run ends, a summary of the log is shown here (one screenshot / one tap to copy).
 *
 * Note: inside TextView(...).apply { } the name `text` means the TextView's own property, so local
 * variables that hold log text must not be called `text`.
 */
class MainActivity : Activity() {
    private class ChipSpec(val label: String, val loader: LoaderChoice?)

    private val ui by lazy { UiKit(this) }
    private lateinit var launcher: BlancLauncher
    private lateinit var accounts: AccountStore
    private lateinit var prefs: SharedPreferences

    private lateinit var content: FrameLayout
    private lateinit var homePage: View
    private lateinit var accountSpinner: Spinner
    private lateinit var avatar: TextView
    private lateinit var versionSpinner: Spinner
    private lateinit var fpsRow: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var playBtn: Button

    private val navButtons = LinkedHashMap<String, Button>()
    private val browsePages = HashMap<BrowsePage.Kind, BrowsePage>()
    private val chips = ArrayList<Pair<ChipSpec, Button>>()
    private var loader = LoaderChoice.VANILLA
    private var versionIds: List<String> = emptyList()
    private var accountNames: List<String> = emptyList()
    private var launchId: String? = null
    private var busy = false

    private fun dp(v: Int) = ui.dp(v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = File(filesDir, "blanc")
        launcher = BlancLauncher(root)
        accounts = AccountStore(File(root, "accounts.json"))
        prefs = getSharedPreferences("blanc", MODE_PRIVATE)

        val shell = LinearLayout(this)
        shell.orientation = LinearLayout.HORIZONTAL
        shell.setBackgroundColor(UiKit.BG)
        shell.addView(buildSidebar(), LinearLayout.LayoutParams(dp(200), -1))
        content = FrameLayout(this)
        shell.addView(content, LinearLayout.LayoutParams(0, -1, 1f))
        setContentView(shell)

        homePage = buildHome()
        val saved = prefs.getString(PREF_LOADER, LoaderChoice.VANILLA.name)
        loader = LoaderChoice.values().firstOrNull { it.name == saved } ?: LoaderChoice.VANILLA
        styleLoaderUi()
        refreshAccounts()
        loadVersions(prefs.getString("version", null))
        showHome()
    }

    override fun onResume() {
        super.onResume()
        showLastRunSummary()
    }

    // ------------------------------------------------------------------ layout

    private fun buildSidebar(): View {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.VERTICAL
        bar.setBackgroundColor(UiKit.SIDEBAR)
        bar.setPadding(dp(12), dp(18), dp(12), dp(10))

        val title = TextView(this)
        title.text = "Blanc Core"
        title.textSize = 20f
        title.setTypeface(title.typeface, Typeface.BOLD)
        title.setTextColor(Color.WHITE)
        bar.addView(title, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

        val items = listOf(
            "home" to "Home",
            BrowsePage.Kind.MOD.name to "Mods",
            BrowsePage.Kind.RESOURCEPACK.name to "Resource packs",
            BrowsePage.Kind.SHADER.name to "Shaders",
        )
        for ((key, name) in items) {
            val b = Button(this)
            b.text = name
            b.setAllCaps(false)
            b.textSize = 15f
            b.gravity = Gravity.CENTER_VERTICAL or Gravity.START
            b.setPadding(dp(14), 0, dp(14), 0)
            b.setOnClickListener {
                if (key == "home") showHome() else showBrowse(BrowsePage.Kind.valueOf(key))
            }
            navButtons[key] = b
            bar.addView(b, LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(6) })
        }

        bar.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))

        val accountRow = LinearLayout(this)
        accountRow.orientation = LinearLayout.HORIZONTAL
        accountRow.gravity = Gravity.CENTER_VERTICAL
        avatar = TextView(this)
        avatar.textSize = 16f
        avatar.setTypeface(avatar.typeface, Typeface.BOLD)
        avatar.setTextColor(Color.BLACK)
        avatar.gravity = Gravity.CENTER
        val circle = android.graphics.drawable.GradientDrawable()
        circle.shape = android.graphics.drawable.GradientDrawable.OVAL
        circle.setColor(UiKit.ACCENT)
        avatar.background = circle
        accountRow.addView(avatar, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(8) })
        accountSpinner = Spinner(this)
        accountRow.addView(accountSpinner, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(accountRow, LinearLayout.LayoutParams(-1, -2))

        val accountButtons = LinearLayout(this)
        accountButtons.orientation = LinearLayout.HORIZONTAL
        accountButtons.addView(ui.flatButton("+ Add") { showAddAccount() }, LinearLayout.LayoutParams(0, -2, 1f))
        accountButtons.addView(ui.flatButton("Remove") { removeSelectedAccount() }, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(accountButtons, LinearLayout.LayoutParams(-1, -2))
        bar.addView(ui.flatButton("Settings") { showSettings() }, LinearLayout.LayoutParams(-1, -2))
        return bar
    }

    private fun buildHome(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(22), dp(18), dp(22), dp(14))

        val title = TextView(this)
        title.text = "Play"
        title.textSize = 26f
        title.setTypeface(title.typeface, Typeface.BOLD)
        title.setTextColor(Color.WHITE)
        col.addView(title)
        col.addView(ui.label("Offline profile. Everything needed is downloaded automatically.").apply { textSize = 12f })

        col.addView(ui.label("Mod loader").apply { setPadding(dp(2), dp(16), 0, dp(6)) })
        val chipRow = LinearLayout(this)
        chipRow.orientation = LinearLayout.HORIZONTAL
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
        col.addView(chipScroll, LinearLayout.LayoutParams(-1, -2))

        fpsRow = LinearLayout(this)
        fpsRow.orientation = LinearLayout.HORIZONTAL
        fpsRow.gravity = Gravity.CENTER_VERTICAL
        fpsRow.addView(
            ui.solidButton("\u26A1 FPS pack", UiKit.ACCENT, Color.BLACK) { installFpsPack() },
            LinearLayout.LayoutParams(dp(150), dp(42)).apply { rightMargin = dp(10) },
        )
        fpsRow.addView(ui.label("Fabric API + Lithium + FerriteCore. More mods: open the Mods page.").apply { textSize = 12f }, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(fpsRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        col.addView(View(this), LinearLayout.LayoutParams(-1, dp(20)))
        statusText = TextView(this)
        statusText.text = "Loading versions..."
        statusText.setTextColor(Color.LTGRAY)
        col.addView(statusText, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progressBar.max = 100
        col.addView(progressBar, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        val versionBox = LinearLayout(this)
        versionBox.background = ui.rounded(UiKit.CARD, 12)
        versionBox.setPadding(dp(8), 0, dp(8), 0)
        versionSpinner = Spinner(this)
        versionBox.addView(versionSpinner, LinearLayout.LayoutParams(-1, dp(52)))
        bottom.addView(versionBox, LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(10) })
        playBtn = ui.solidButton("PLAY", UiKit.ACCENT, Color.BLACK) { onPlay() }
        playBtn.textSize = 20f
        playBtn.isEnabled = false
        bottom.addView(playBtn, LinearLayout.LayoutParams(dp(170), dp(52)))
        col.addView(bottom, LinearLayout.LayoutParams(-1, -2))

        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.addView(col, FrameLayout.LayoutParams(-1, -1))
        return scroll
    }

    // ------------------------------------------------------------------ navigation

    private fun styleNav(active: String) {
        for ((key, b) in navButtons) {
            val on = key == active
            b.background = ui.rounded(if (on) UiKit.ACCENT else Color.TRANSPARENT, 12)
            b.setTextColor(if (on) Color.BLACK else Color.WHITE)
        }
    }

    private fun showPage(key: String, page: View) {
        content.removeAllViews()
        content.addView(page, FrameLayout.LayoutParams(-1, -1))
        styleNav(key)
    }

    private fun showHome() = showPage("home", homePage)

    private fun showBrowse(kind: BrowsePage.Kind) {
        val page = browsePages.getOrPut(kind) {
            BrowsePage(this, kind, File(filesDir, "blanc/game")) { selected() to loader }
        }
        showPage(kind.name, page.view)
        page.refresh()
    }

    // ------------------------------------------------------------------ loader + FPS pack

    private fun selectLoader(l: LoaderChoice) {
        loader = l
        prefs.edit().putString(PREF_LOADER, l.name).apply()
        styleLoaderUi()
        refreshStatus()
    }

    /** Colors the loader buttons and shows the FPS pack row only for Fabric / Quilt. */
    private fun styleLoaderUi() {
        for ((spec, button) in chips) {
            val available = spec.loader != null
            val active = spec.loader == loader
            button.background = ui.rounded(if (active) UiKit.ACCENT else UiKit.CARD, 21, if (active) null else UiKit.CARD_LIGHT)
            button.setTextColor(if (active) Color.BLACK else if (available) Color.WHITE else Color.GRAY)
        }
        fpsRow.visibility = if (loader == LoaderChoice.VANILLA) View.GONE else View.VISIBLE
    }

    private fun installFpsPack() {
        val mc = selected() ?: return
        val current = loader
        if (current == LoaderChoice.VANILLA || busy) return
        busy = true
        statusText.text = "Downloading FPS pack..."
        Thread {
            val msg = try {
                val log = StringBuilder()
                val files = ModrinthMods().install(
                    mc, current.modrinthLoaders, ModrinthMods.FPS_PACK, File(filesDir, "blanc/game/mods"),
                ) { log.appendLine(it) }
                "FPS pack: ${files.size}/${ModrinthMods.FPS_PACK.size} installed\n$log"
            } catch (t: Throwable) {
                "FPS pack failed: ${t.message}"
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
        val view = TextView(this)
        view.text = Diagnostics.summary(logText, mgLog)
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
        val names = if (accountNames.isEmpty()) listOf("(no account)") else accountNames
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

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(12), dp(20), dp(4))
        val ramText = TextView(this)
        val seek = SeekBar(this)
        seek.max = steps
        seek.progress = if (current == 0) steps / 2 else (current - MIN_RAM) / 128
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
        val engineBtn = Button(this)
        engineBtn.text = "Test native engine"
        engineBtn.setOnClickListener {
            try {
                PojavRuntime.loadNative()
                Toast.makeText(this, "libpojavexec loaded OK", Toast.LENGTH_LONG).show()
            } catch (t: Throwable) {
                Toast.makeText(this, "Engine failed: $t", Toast.LENGTH_LONG).show()
            }
        }
        box.addView(engineBtn)
        val logBtn = Button(this)
        logBtn.text = "Show last game log"
        logBtn.setOnClickListener { showLog() }
        box.addView(logBtn)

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
        val logContent = if (f.exists()) f.readText().takeLast(12000) else "(no game log yet)"
        val view = TextView(this)
        view.text = logContent.ifBlank { "(log is empty)" }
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

    companion object {
        const val PREF_RAM = "ram_mb"
        private const val PREF_LOG_SEEN = "log_seen"
        private const val PREF_LOADER = "loader"
        private const val MIN_RAM = 768
    }
}
