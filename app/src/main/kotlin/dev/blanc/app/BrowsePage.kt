package dev.blanc.app

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import dev.blanc.core.LoaderChoice
import dev.blanc.core.mods.ModrinthMods
import java.io.File

/**
 * Browse page for mods, resource packs or shaders from Modrinth: search box + grid of cards
 * (icon, name, author, description, Install). Files go to the game folder of the selected version.
 */
class BrowsePage(
    private val activity: Activity,
    private val kind: Kind,
    private val gameDir: File,
    /** Currently selected game version (may be null) and loader. */
    private val current: () -> Pair<String?, LoaderChoice>,
) {
    enum class Kind(val projectType: String, val folder: String, val title: String, val hint: String) {
        MOD("mod", "mods", "Mods", "Search mods"),
        RESOURCEPACK("resourcepack", "resourcepacks", "Resource packs", "Search resource packs"),
        SHADER("shader", "shaderpacks", "Shaders", "Search shaders (need Iris + Sodium)"),
    }

    private val ui = UiKit(activity)
    private var hits: List<ModrinthMods.Hit> = emptyList()
    private val installed = HashSet<String>()
    private var lastKey: String? = null
    private val status = TextView(activity)
    private val input = EditText(activity)

    private val adapter = object : BaseAdapter() {
        override fun getCount() = hits.size
        override fun getItem(position: Int): Any = hits[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View = card(hits[position])
    }

    val view: View = build()

    private fun build(): View {
        val page = LinearLayout(activity)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(ui.dp(18), ui.dp(14), ui.dp(18), ui.dp(10))

        val titleRow = LinearLayout(activity)
        titleRow.orientation = LinearLayout.HORIZONTAL
        titleRow.gravity = android.view.Gravity.CENTER_VERTICAL
        val title = TextView(activity)
        title.text = "Browse ${kind.title}"
        title.textSize = 22f
        title.setTypeface(title.typeface, Typeface.BOLD)
        title.setTextColor(Color.WHITE)
        titleRow.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        status.setTextColor(UiKit.MUTED)
        status.textSize = 12f
        titleRow.addView(status)
        page.addView(titleRow, LinearLayout.LayoutParams(-1, -2))

        val searchRow = LinearLayout(activity)
        searchRow.orientation = LinearLayout.HORIZONTAL
        input.hint = kind.hint
        input.setSingleLine()
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(Color.GRAY)
        input.background = ui.rounded(UiKit.CARD, 12)
        input.setPadding(ui.dp(14), 0, ui.dp(14), 0)
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH
        input.setOnEditorActionListener { _, _, _ ->
            search()
            true
        }
        searchRow.addView(input, LinearLayout.LayoutParams(0, ui.dp(44), 1f).apply { rightMargin = ui.dp(8) })
        searchRow.addView(
            ui.solidButton("Search", UiKit.ACCENT, Color.BLACK) { search() },
            LinearLayout.LayoutParams(ui.dp(100), ui.dp(44)),
        )
        page.addView(searchRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10); bottomMargin = ui.dp(10) })

        val grid = GridView(activity)
        grid.numColumns = 3
        grid.horizontalSpacing = ui.dp(10)
        grid.verticalSpacing = ui.dp(10)
        grid.setSelector(android.R.color.transparent)
        grid.adapter = adapter
        page.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        return page
    }

    /** Called when the page is shown: loads results when the version/loader changed. */
    fun refresh() {
        val (mc, loader) = current()
        val key = "$mc|${loader.name}"
        if (key != lastKey || hits.isEmpty()) search()
    }

    private fun search() {
        val (mc, loader) = current()
        if (kind == Kind.MOD && loader == LoaderChoice.VANILLA) {
            hits = emptyList()
            adapter.notifyDataSetChanged()
            status.text = "Choose Fabric or Quilt on Home to browse mods"
            return
        }
        val key = "$mc|${loader.name}"
        val query = input.text.toString().trim()
        val categories = if (kind == Kind.MOD) loader.modrinthLoaders else emptyList()
        status.text = "Searching..."
        Thread {
            try {
                val result = ModrinthMods().search(query, kind.projectType, mc, categories)
                activity.runOnUiThread {
                    hits = result
                    lastKey = key
                    adapter.notifyDataSetChanged()
                    status.text = "${result.size} results for ${mc ?: "all versions"}"
                }
            } catch (t: Throwable) {
                activity.runOnUiThread { status.text = "Search failed: ${t.message}" }
            }
        }.start()
    }

    private fun card(hit: ModrinthMods.Hit): View {
        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.background = ui.rounded(UiKit.CARD, 14)
        card.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))

        val top = LinearLayout(activity)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = android.view.Gravity.CENTER_VERTICAL
        val icon = ImageView(activity)
        icon.scaleType = ImageView.ScaleType.FIT_CENTER
        ImageLoader.load(activity, hit.iconUrl, icon)
        top.addView(icon, LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)).apply { rightMargin = ui.dp(10) })
        val names = LinearLayout(activity)
        names.orientation = LinearLayout.VERTICAL
        val name = TextView(activity)
        name.text = hit.title
        name.textSize = 14f
        name.setTypeface(name.typeface, Typeface.BOLD)
        name.setTextColor(Color.WHITE)
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        val author = TextView(activity)
        author.text = "by ${hit.author}"
        author.textSize = 11f
        author.setTextColor(UiKit.MUTED)
        author.maxLines = 1
        names.addView(name)
        names.addView(author)
        top.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(top)

        val desc = TextView(activity)
        desc.text = hit.description
        desc.textSize = 12f
        desc.setTextColor(UiKit.MUTED)
        desc.maxLines = 2
        desc.ellipsize = TextUtils.TruncateAt.END
        card.addView(desc, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8); bottomMargin = ui.dp(8) })

        var buttonRef: Button? = null
        val button = ui.solidButton(if (hit.slug in installed) "Installed" else "Install", UiKit.ACCENT, Color.BLACK) {
            buttonRef?.let { install(hit, it) }
        }
        buttonRef = button
        card.addView(button, LinearLayout.LayoutParams(-1, ui.dp(36)))
        return card
    }

    private fun install(hit: ModrinthMods.Hit, button: Button) {
        val (mc, loader) = current()
        if (mc == null) {
            Toast.makeText(activity, "Pick a version on Home first", Toast.LENGTH_SHORT).show()
            return
        }
        if (kind == Kind.MOD && loader == LoaderChoice.VANILLA) {
            Toast.makeText(activity, "Choose Fabric or Quilt on Home first", Toast.LENGTH_SHORT).show()
            return
        }
        button.isEnabled = false
        button.text = "Installing..."
        val loaders = if (kind == Kind.MOD) loader.modrinthLoaders else emptyList()
        Thread {
            val file = try {
                ModrinthMods().installOne(mc, loaders, hit.slug, File(gameDir, kind.folder))
            } catch (t: Throwable) {
                null
            }
            activity.runOnUiThread {
                if (file != null) {
                    installed.add(hit.slug)
                    button.text = "Installed"
                } else {
                    button.isEnabled = true
                    button.text = "Install"
                    Toast.makeText(activity, "No build of ${hit.title} for $mc", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
