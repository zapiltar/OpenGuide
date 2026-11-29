package com.openguide.tv.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.openguide.tv.BuildConfig
import com.openguide.tv.data.BarMode
import com.openguide.tv.data.CATEGORY_ALL
import com.openguide.tv.data.CATEGORY_CRT
import com.openguide.tv.data.CATEGORY_FAVORITES
import com.openguide.tv.data.Channel
import com.openguide.tv.data.CrtStretch
import com.openguide.tv.data.LANGUAGE_ALL
import com.openguide.tv.data.Programme
import com.openguide.tv.data.REGION_WORLD
import com.openguide.tv.data.Repo

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

data class PickerItem(val id: String, val label: String)

fun regionLabel(repo: Repo): String {
    val r = repo.region
    return "Region: " + if (r == REGION_WORLD) "Worldwide" else repo.catalog.value?.countries?.firstOrNull { it.code == r }?.name ?: r
}

fun languageLabel(repo: Repo): String {
    val l = repo.language
    return "Language: " + if (l == LANGUAGE_ALL) "All" else repo.catalog.value?.languages?.firstOrNull { it.code == l }?.name ?: l
}

/** A frame to line up with the edge of the picture, so the UI can stay inside what the tube shows. */
class OverscanOverlay(ctx: Context) : View(ctx) {
    private val line = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = ctx.dpf(4f)
    }
    private val text = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 18f * resources.displayMetrics.scaledDensity
        typeface = Look.boldFace
        textScaleX = Look.textScaleX
        textAlign = Paint.Align.CENTER
    }
    private var insetX = 0
    private var insetY = 0

    init {
        setBackgroundColor(Color.BLACK)
        visibility = GONE
    }

    val isShowing get() = visibility == VISIBLE

    fun show(xPercent: Int, yPercent: Int) {
        visibility = VISIBLE
        update(xPercent, yPercent)
    }

    fun update(xPercent: Int, yPercent: Int) {
        insetX = xPercent
        insetY = yPercent
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val x = width * insetX / 100f
        val y = height * insetY / 100f
        val half = line.strokeWidth / 2
        c.drawRect(x + half, y + half, width - x - half, height - y - half, line)
        val mid = width / 2f
        var ty = height * 0.40f
        val step = text.textSize * 1.5f
        listOf(
            "Fit the white frame to your screen",
            "Left / Right: narrower / wider",
            "Up / Down: taller / shorter",
            "Width $insetX%   Height $insetY%",
            "OK or Back: done",
        ).forEach {
            c.drawText(it, mid, ty, text)
            ty += step
        }
    }
}

/** Full-screen scrim with a centred list; every choice in the app (region, category, source) uses it. */
class PickerOverlay(ctx: Context) : FrameLayout(ctx) {
    private val title = ctx.label(size = 18f, bold = true)
    private val list = RecyclerView(ctx).apply {
        layoutManager = LinearLayoutManager(ctx)
        itemAnimator = null
    }
    private var pickListener: (PickerItem) -> Unit = {}
    private var returnFocus: View? = null
    private lateinit var panel: View

    init {
        setBackgroundColor(Color.parseColor("#B3050814"))
        visibility = GONE
        isClickable = true
        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect(Palette.PANEL, ctx.dpf(10f))
            setPadding(ctx.dp(16), ctx.dp(14), ctx.dp(16), ctx.dp(14))
        }
        panel.addView(title, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = ctx.dp(10) })
        panel.addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        this.panel = panel
        addView(panel, LayoutParams(ctx.dp(420), ctx.dp(420), Gravity.CENTER))
    }

    val isShowing get() = visibility == VISIBLE

    /** @param focus the row to start on, when that shouldn't be the one that's ticked. */
    fun show(heading: String, items: List<PickerItem>, selected: String?, focus: String? = selected, onPick: (PickerItem) -> Unit) {
        title.text = heading
        pickListener = onPick
        returnFocus = rootView.findFocus()
        // Fits short lists; long ones (like regions) scroll inside the maximum height.
        panel.layoutParams = panel.layoutParams.apply { height = minOf(context.dp(420), context.dp(72 + 38 * items.size)) }
        val start = items.indexOfFirst { it.id == focus }.coerceAtLeast(0)
        list.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = items.size
            override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(
                context.focusButton("", 15f) {}.apply {
                    layoutParams = RecyclerView.LayoutParams(MATCH, context.dp(38))
                }
            ) {}
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) {
                val item = items[i]
                (h.itemView as TextView).apply {
                    text = (if (item.id == selected) "✓  " else "") + item.label
                    setOnClickListener {
                        hide()
                        pickListener(item)
                    }
                }
            }
        }
        visibility = VISIBLE
        (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(start, context.dp(120))
        list.post {
            list.findViewHolderForAdapterPosition(start)?.itemView?.requestFocus() ?: list.requestFocus()
        }
    }

    /** Hands focus back, because a hidden view's focus otherwise jumps to the first tab. */
    fun hide() {
        visibility = GONE
        returnFocus?.takeIf { it.isShown }?.requestFocus()
        returnFocus = null
    }
}

/** Channel browser: categories and search on the left, a grid of channels on the right. */
class BrowserScreen(
    ctx: Context,
    private val repo: Repo,
    private val logos: Logos,
    private val onTune: (Channel, List<Channel>) -> Unit,
    private val onToggleFavorite: (Channel) -> Unit,
    private val onOptions: (Channel, List<Channel>) -> Unit,
    private val onPickRegion: () -> Unit,
    private val onPickLanguage: () -> Unit,
) : LinearLayout(ctx) {

    var category = CATEGORY_ALL
        private set
    private var query = ""
    private var airing: Map<String, Programme> = emptyMap()
    private var channels: List<Channel> = emptyList()
    private val countLabel = ctx.label(size = 13f, color = Palette.MUTED)
    private val regionButton = ctx.focusButton("", 13f) { onPickRegion() }
    private val languageButton = ctx.focusButton("", 13f) { onPickLanguage() }

    /** In patron mode the region and language are the bar's, so their buttons go. */
    fun setPatron(on: Boolean) {
        regionButton.visibility = if (on) GONE else VISIBLE
        languageButton.visibility = if (on) GONE else VISIBLE
    }
    private val search = EditText(ctx).apply {
        hint = "Search channels"
        setHintTextColor(Palette.FAINT)
        setTextColor(Palette.TEXT)
        textSize = 14f
        typeface = Look.plainFace
        textScaleX = Look.textScaleX
        setSingleLine()
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        setPadding(ctx.dp(10), ctx.dp(6), ctx.dp(10), ctx.dp(6))
        background = roundRect(Palette.CELL, ctx.dpf(6f))
        setOnFocusChangeListener { v, has ->
            v.background = roundRect(Palette.CELL, ctx.dpf(6f), Palette.ACCENT, if (has) ctx.dp(2) else 0)
        }
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString().orEmpty()
                reload()
            }
        })
    }
    private val categoryList = RecyclerView(ctx).apply {
        layoutManager = LinearLayoutManager(ctx)
        itemAnimator = null
    }
    private val grid = RecyclerView(ctx).apply {
        layoutManager = GridLayoutManager(ctx, if (Look.crt) 2 else 3)
        itemAnimator = null
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        clipToPadding = false
        setPadding(0, 0, 0, ctx.dp(24))
    }
    private val gridAdapter = ChannelAdapter()
    private var categoryRows: List<PickerItem> = emptyList()
    private val categoryAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = categoryRows.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(
            context.focusButton("", 13.5f) {}.apply { layoutParams = RecyclerView.LayoutParams(MATCH, context.dp(30)) }
        ) {}
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) {
            val item = categoryRows[i]
            (h.itemView as TextView).apply {
                text = item.label
                val color = if (item.id == category) Palette.ACCENT else Palette.TEXT
                tag = color
                setTextColor(if (hasFocus()) Palette.ON_ACCENT else color)
                setOnClickListener {
                    category = item.id
                    refresh()
                }
            }
        }
    }

    init {
        orientation = HORIZONTAL
        val left = LinearLayout(ctx).apply { orientation = VERTICAL }
        left.addView(search, LayoutParams(MATCH, ctx.dp(34)).apply { bottomMargin = ctx.dp(6) })
        left.addView(regionButton, LayoutParams(MATCH, ctx.dp(30)))
        left.addView(languageButton, LayoutParams(MATCH, ctx.dp(30)))
        left.addView(categoryList, LayoutParams(MATCH, 0, 1f).apply { bottomMargin = ctx.dp(120) })
        addView(left, LayoutParams(ctx.dp(200), MATCH).apply { rightMargin = ctx.dp(12) })

        val right = LinearLayout(ctx).apply { orientation = VERTICAL }
        right.addView(countLabel, LayoutParams(MATCH, ctx.dp(22)))
        right.addView(grid, LayoutParams(MATCH, 0, 1f))
        addView(right, LayoutParams(0, MATCH, 1f))
        grid.adapter = gridAdapter
        categoryList.adapter = categoryAdapter
    }

    fun refresh() {
        val c = repo.catalog.value ?: return
        regionButton.text = regionLabel(repo)
        languageButton.text = languageLabel(repo)
        val lineup = repo.filtered(CATEGORY_ALL) // what each row will actually show
        val counts = HashMap<String, Int>()
        lineup.forEach { ch -> ch.categories.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        val rows = buildList {
            add(PickerItem(CATEGORY_ALL, "All channels (${lineup.size})"))
            add(PickerItem(CATEGORY_FAVORITES, "★ Favorites (${repo.favorites.value.size})"))
            add(PickerItem(CATEGORY_CRT, "CRT list (${repo.crtList.value.size})"))
            c.categories.filter { (counts[it.id] ?: 0) > 0 }
                .forEach { add(PickerItem(it.id, "${it.name} (${counts[it.id]})")) }
        }
        val changed = rows != categoryRows
        categoryRows = rows
        // Rebinding in place keeps focus on the row; replacing the rows would drop it.
        if (changed) categoryAdapter.notifyDataSetChanged() else categoryAdapter.notifyItemRangeChanged(0, rows.size)
        reload()
    }

    fun setAiring(map: Map<String, Programme>) {
        airing = map
        // In place, not notifyDataSetChanged: this runs on a timer and must not steal focus.
        gridAdapter.notifyItemRangeChanged(0, channels.size)
    }

    private fun reload() {
        val next = repo.filtered(category, query)
        if (next == channels) {
            gridAdapter.notifyItemRangeChanged(0, channels.size)
            return
        }
        val hadFocus = grid.hasFocus()
        channels = next
        countLabel.text = "${channels.size} channels"
        gridAdapter.notifyDataSetChanged()
        grid.scrollToPosition(0)
        if (hadFocus) focusFirst()
    }

    /** The grid may not have laid out yet right after being shown, so wait for its first card. */
    fun focusFirst(triesLeft: Int = 10) {
        grid.post {
            val first = grid.findViewHolderForAdapterPosition(0)?.itemView
            when {
                first != null -> first.requestFocus()
                triesLeft > 0 && channels.isNotEmpty() -> focusFirst(triesLeft - 1)
                else -> regionButton.requestFocus()
            }
        }
    }

    private inner class ChannelAdapter : RecyclerView.Adapter<ChannelAdapter.Holder>() {
        inner class Holder(val root: FrameLayout) : RecyclerView.ViewHolder(root) {
            val logo = ImageView(root.context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
            val name = root.context.label(size = 14f, bold = true)
            val now = root.context.label(size = 12f, color = Palette.MUTED)
            val progress = ProgressBar(root.context, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
            init {
                val c = root.context
                val col = LinearLayout(c).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(c.dp(8), c.dp(6), c.dp(8), c.dp(6))
                }
                col.addView(logo, LayoutParams(c.dp(56), c.dp(40)).apply { rightMargin = c.dp(8) })
                val text = LinearLayout(c).apply { orientation = VERTICAL }
                text.addView(name, LayoutParams(MATCH, WRAP))
                text.addView(now, LayoutParams(MATCH, WRAP).apply { topMargin = c.dp(3) })
                text.addView(progress, LayoutParams(MATCH, c.dp(3)).apply { topMargin = c.dp(4) })
                col.addView(text, LayoutParams(0, WRAP, 1f))
                root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
            }
        }

        override fun getItemCount() = channels.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val c = parent.context
            val root = FrameLayout(c).apply {
                isFocusable = true
                isClickable = true
                layoutParams = RecyclerView.LayoutParams(MATCH, c.dp(68)).apply {
                    setMargins(c.dp(3), c.dp(3), c.dp(3), c.dp(3))
                }
                background = roundRect(Palette.CELL, c.dpf(6f))
            }
            val h = Holder(root)
            root.setOnFocusChangeListener { v, has ->
                v.background = if (has) roundRect(Palette.CELL_NOW, c.dpf(6f), Palette.ACCENT, c.dp(2))
                else roundRect(Palette.CELL, c.dpf(6f))
            }
            return h
        }

        override fun onBindViewHolder(h: Holder, i: Int) {
            val ch = channels[i]
            val fav = ch.id in repo.favorites.value
            h.name.text = (if (fav) "★ " else "") + "${repo.numbers[ch.id] ?: ""}  ${ch.name}"
            h.name.setTextColor(if (ch.id in repo.deadChannels) Palette.FAINT else Palette.TEXT)
            val p = airing[ch.id]
            val now = System.currentTimeMillis()
            h.now.text = p?.title ?: if (ch.id in repo.deadChannels) "Unavailable right now" else "No listings"
            if (p != null) {
                h.progress.visibility = View.VISIBLE
                h.progress.progress = (1000 * (now - p.start) / (p.stop - p.start).coerceAtLeast(1)).toInt()
            } else {
                h.progress.visibility = View.INVISIBLE
            }
            bindLogo(h, ch)
            h.root.setOnClickListener { onTune(ch, channels) }
            h.root.setOnLongClickListener {
                onOptions(ch, channels)
                true
            }
            h.root.setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_MENU && ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) {
                    onToggleFavorite(ch)
                    val pos = h.bindingAdapterPosition
                    if (pos >= 0) notifyItemChanged(pos)
                    true
                } else false
            }
        }

        private fun bindLogo(h: Holder, ch: Channel) {
            h.logo.tag = ch.id
            val bmp = logos.get(ch.logo) {
                if (h.logo.tag == ch.id) logos.get(ch.logo) {}?.let(h.logo::setImageBitmap)
            }
            h.logo.setImageBitmap(bmp)
        }
    }
}

/** Shows the crop amounts over the playing video, leaving the picture visible while they're adjusted. */
class CropOverlay(ctx: Context) : FrameLayout(ctx) {
    private val text = ctx.label(size = 15f, lines = 3).apply {
        gravity = Gravity.CENTER
        background = roundRect(Palette.PANEL, ctx.dpf(6f))
        setPadding(ctx.dp(14), ctx.dp(8), ctx.dp(14), ctx.dp(8))
    }

    init {
        visibility = GONE
        addView(text, LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = ctx.dp(12) })
    }

    val isShowing get() = visibility == VISIBLE

    fun show(x: Int, y: Int) {
        visibility = VISIBLE
        update(x, y)
    }

    fun update(x: Int, y: Int) {
        text.text = "Crop for this channel: top and bottom $y%, sides $x%\n" +
            "Up/Down: top and bottom   Left/Right: sides\nOK or Back: done"
    }
}

/**
 * The D-pad ring on the PIN pad: Up, Right, Down and Left are 1 to 4 and OK is 0, or 5 to 9 after Menu.
 * Nothing on it lights up when a key is pressed, so people watching can't tell what was entered.
 */
private class PinRing(ctx: Context) : View(ctx) {
    var high = false
        set(v) { field = v; invalidate() }
    private val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40FFFFFF }
    private val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000 }
    private val digit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = ctx.dpf(30f) * Look.fontScale
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(cx, cy)
        canvas.drawCircle(cx, cy, r, outer)
        canvas.drawCircle(cx, cy, r * 0.45f, inner)
        val base = if (high) 5 else 0
        val mid = (digit.descent() + digit.ascent()) / 2
        val arm = r * 0.73f
        listOf(0f to 0f, 0f to -arm, arm to 0f, 0f to arm, -arm to 0f).forEachIndexed { i, (dx, dy) ->
            canvas.drawText((base + i).toString(), cx + dx, cy + dy - mid, digit)
        }
    }
}

/**
 * A staff PIN pad like a Fire TV's: the D-pad enters digits on a ring that never shows which way was
 * pressed, and only dots appear. The PIN is checked as soon as its last digit is in.
 */
class PinPad(ctx: Context) : FrameLayout(ctx) {
    private val title = ctx.label(size = 20f, bold = true)
    private val slots = ctx.label(size = 28f).apply { gravity = Gravity.CENTER; letterSpacing = 0.2f }
    private val message = ctx.label(size = 14f, color = Palette.MUTED, lines = 2).apply { gravity = Gravity.CENTER }
    private val ring = PinRing(ctx)
    private val cancelHint = ctx.label("Back: Cancel", size = 14f, color = Palette.MUTED)
    private val setHint = ctx.label(size = 14f, color = Palette.MUTED).apply { gravity = Gravity.END }
    private val entered = StringBuilder()
    /** How many digits the PIN has, or null if the bar server doesn't know (then Hold OK checks it). */
    private var length: Int? = null
    private var okDown = false
    private var okHeld = false
    private var onSubmit: (String) -> Unit = {}
    var busy = false
        set(v) { field = v; draw() }

    init {
        visibility = GONE
        setBackgroundColor(0xCC000000.toInt())
        isClickable = true
        val hints = LinearLayout(ctx).apply {
            addView(cancelHint, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(setHint, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect(Palette.PANEL, ctx.dpf(10f))
            setPadding(ctx.dp(28), ctx.dp(20), ctx.dp(28), ctx.dp(18))
            addView(title)
            addView(slots, LinearLayout.LayoutParams(MATCH, ctx.dp(46)).apply { topMargin = ctx.dp(10) })
            addView(message, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ctx.dp(4) })
            addView(ring, LinearLayout.LayoutParams(ctx.dp(190), ctx.dp(190)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = ctx.dp(12) })
            addView(hints, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ctx.dp(16) })
        }
        addView(panel, LayoutParams(ctx.dp(360), WRAP, Gravity.CENTER))
    }

    val isShowing get() = visibility == VISIBLE

    /** @param pinLength how many digits the PIN has, or null if unknown. */
    fun show(heading: String, pinLength: Int?, submit: (String) -> Unit) {
        title.text = heading
        length = pinLength?.takeIf { it in MIN..MAX }
        onSubmit = submit
        okDown = false
        busy = false
        clear()
        visibility = VISIBLE
    }

    fun hide() {
        visibility = GONE
        entered.clear()
    }

    /** Says what went wrong and clears what was entered, ready for another try. */
    fun fail(text: String) {
        busy = false
        clear()
        message.setTextColor(Palette.BAD)
        message.text = text
    }

    private fun normalMessage() {
        message.setTextColor(Palette.MUTED)
        message.text = if (length == null) "Hold OK to check the PIN" else ""
    }

    private fun clear() {
        entered.clear()
        ring.high = false
        normalMessage()
        draw()
    }

    private fun draw() {
        val n = length
        slots.text = when {
            busy -> "Checking…"
            n != null -> (0 until n).joinToString("  ") { if (it < entered.length) "●" else "_" }
            entered.isEmpty() -> "_"
            else -> List(entered.length) { "●" }.joinToString("  ")
        }
        setHint.text = if (ring.high) "Menu: 0–4" else "Menu: 5–9"
    }

    private fun type(d: Int) {
        if (entered.length >= MAX) return
        entered.append(d)
        if (message.currentTextColor == Palette.BAD) normalMessage()
        draw()
        if (entered.length == (length ?: MAX)) submit()
    }

    private fun submit() {
        if (entered.length < MIN) {
            message.setTextColor(Palette.BAD)
            message.text = "The PIN is at least $MIN digits"
            return
        }
        val pin = entered.toString()
        entered.clear()
        busy = true
        onSubmit(pin)
    }

    /** @return whether the key was used. */
    fun handleKey(event: KeyEvent): Boolean {
        if (busy) return true
        val code = event.keyCode
        val base = if (ring.high) 5 else 0
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
            // OK is a digit on release, so holding it can check the PIN instead. A release without a
            // press here belongs to the press that opened the pad.
            when {
                event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 -> { okDown = true; okHeld = false }
                event.action == KeyEvent.ACTION_DOWN -> if (okDown && !okHeld) { okHeld = true; submit() }
                event.action == KeyEvent.ACTION_UP -> { if (okDown && !okHeld) type(base); okDown = false }
            }
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return true
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> type(base + 1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> type(base + 2)
            KeyEvent.KEYCODE_DPAD_DOWN -> type(base + 3)
            KeyEvent.KEYCODE_DPAD_LEFT -> type(base + 4)
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> type(code - KeyEvent.KEYCODE_0)
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { ring.high = !ring.high; draw() }
            KeyEvent.KEYCODE_DEL -> if (entered.isNotEmpty()) { entered.setLength(entered.length - 1); draw() }
            KeyEvent.KEYCODE_BACK -> hide()
        }
        return true
    }

    private companion object {
        const val MIN = 4
        const val MAX = 8
    }
}

/** Everything the settings screen asks the activity to do. */
interface SettingsActions {
    fun pickRegion()
    fun pickLanguage()
    fun listsChanged()
    fun crtLookChanged()
    fun crtPictureChanged()
    fun calibrateOverscan()
    fun checkForUpdate()
    fun barMode()
    fun patronMode()
}

/** Region, display options, refresh, and where the data comes from. Scrolls, as it outgrew a TV screen. */
class SettingsScreen(
    ctx: Context,
    private val repo: Repo,
    private val bar: BarMode,
    private val actions: SettingsActions,
) : LinearLayout(ctx) {
    private val prefs get() = repo.prefs
    private fun row(onClick: () -> Unit) = context.focusButton("", 16f, onClick)

    private val region = row { actions.pickRegion() }
    private val language = row { actions.pickLanguage() }
    private val onlyListed = row {
        prefs.onlyWithListings = !prefs.onlyWithListings
        refresh()
        actions.listsChanged()
    }
    private val hideDead = row {
        prefs.hideDead = !prefs.hideDead
        refresh()
        actions.listsChanged()
    }
    private val dpadSurf = row {
        prefs.dpadChangesChannel = !prefs.dpadChangesChannel
        refresh()
    }
    private val refreshNow = row { repo.refreshAll() }.apply { text = "Refresh channels and listings now" }
    private val update = row { actions.checkForUpdate() }
    private val barRow = row { actions.barMode() }
    private val patronRow = row { actions.patronMode() }

    private val crtMode = row {
        prefs.crtMode = !prefs.crtMode
        actions.crtLookChanged()
    }
    private val crtStretch = row {
        prefs.crtStretch = CrtStretch.entries[(prefs.crtStretch.ordinal + 1) % CrtStretch.entries.size]
        refresh()
        actions.crtPictureChanged()
    }
    private val crtSignal = row {
        prefs.crtSqueezed = !prefs.crtSqueezed
        actions.crtLookChanged()
    }
    private val crtOverscan = row { actions.calibrateOverscan() }
    private val crtOverscanVideo = row {
        prefs.crtOverscanVideo = !prefs.crtOverscanVideo
        refresh()
        actions.crtPictureChanged()
    }
    private val crtGuideChannel = row {
        prefs.guideChannel = !prefs.guideChannel
        refresh()
        actions.listsChanged()
    }
    private val crtStatic = row {
        prefs.channelStatic = !prefs.channelStatic
        refresh()
    }
    private val crtStaticSound = row {
        prefs.staticSound = !prefs.staticSound
        refresh()
    }
    private val crtRows = listOf(crtStretch, crtSignal, crtOverscan, crtOverscanVideo, crtGuideChannel, crtStatic, crtStaticSound)

    private val stats = ctx.label(size = 13.5f, color = Palette.MUTED, lines = 8)
    private val credits = ctx.label(
        "Channels and streams come from the iptv-org project. Listings come from i.mjh.nz, EPGShare and EPG.PW. " +
            "OpenGuide hosts no video and only links to publicly listed streams; some may be offline or blocked in your area.\n\n" +
            "In the guide: OK watches, and holding OK opens options (preview, favorite, CRT list). Hold Up or Down to scroll faster. " +
            "Channel Up and Down page through the guide. Back returns to your channel and the current time, then to the tabs.\n" +
            "While watching: Channel Up and Down change channel, OK shows info, Left returns to the last channel, " +
            "Right or holding OK opens options: subtitles and, in CRT mode, picture and crop, all saved for each channel.\n" +
            "Remotes with Menu, Play/Pause, Rewind or Fast Forward buttons can use those as shortcuts.",
        size = 12.5f, color = Palette.FAINT, lines = 14,
    )

    init {
        orientation = VERTICAL
        val col = LinearLayout(ctx).apply { orientation = VERTICAL }
        val width = if (Look.crt) MATCH else ctx.dp(620)
        listOf(barRow, patronRow, region, language, onlyListed, hideDead, dpadSurf, crtMode, crtStretch, crtSignal, crtOverscan, crtOverscanVideo, crtGuideChannel, crtStatic, crtStaticSound, refreshNow, update).forEach {
            col.addView(it, LayoutParams(width, ctx.dp(40)).apply { bottomMargin = ctx.dp(4) })
        }
        col.addView(stats, LayoutParams(MATCH, WRAP).apply { topMargin = ctx.dp(14); bottomMargin = ctx.dp(14) })
        col.addView(credits, LayoutParams(MATCH, WRAP).apply { bottomMargin = ctx.dp(16) })
        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        addView(scroll, LayoutParams(MATCH, MATCH))
    }

    private fun onOff(v: Boolean) = if (v) "On" else "Off"

    fun refresh() {
        repo.catalog.value ?: return
        region.text = regionLabel(repo)
        language.text = languageLabel(repo)
        onlyListed.text = "Only channels with listings: " + onOff(prefs.onlyWithListings)
        hideDead.text = "Hide channels with no working source: " + onOff(prefs.hideDead)
        dpadSurf.text = "D-pad Up/Down change channel: " + onOff(prefs.dpadChangesChannel)
        crtMode.text = "CRT TV mode: " + onOff(prefs.crtMode)
        crtStretch.text = "Default picture: " + prefs.crtStretch.label
        crtSignal.text = "Signal: " + if (prefs.crtSqueezed) "Squeezed to 4:3 (most adapters)" else "Shape kept"
        crtOverscan.text = "Adjust overscan (${prefs.crtOverscanX}% wide, ${prefs.crtOverscanY}% high)"
        crtOverscanVideo.text = "Keep video inside overscan: " + onOff(prefs.crtOverscanVideo)
        crtGuideChannel.text = "Guide channel (channel 0): " + onOff(prefs.guideChannel)
        crtStatic.text = "Static when changing channel: " + onOff(prefs.channelStatic)
        crtStaticSound.text = "Static sound: " + onOff(prefs.staticSound)
        crtRows.forEach { it.visibility = if (prefs.crtMode) VISIBLE else GONE }
        if (update.text.isNullOrEmpty()) setUpdateText(null)
        barRow.visibility = if (bar.available) VISIBLE else GONE
        barRow.text = when {
            !bar.linked -> "Bar mode: Off. Link this TV to a bar"
            else -> "Bar mode: " + listOfNotNull(bar.feed.value?.venue?.name, bar.screenName?.let { "screen “$it”" }).joinToString(", ").ifEmpty { "Linked" }
        }
        patronRow.visibility = if (bar.available && bar.linked) VISIBLE else GONE
        patronRow.text = if (bar.feed.value?.staffPin == true) "Patron mode: Off. Turn it on"
            else "Patron mode: set a staff PIN on the bar site first"
    }

    /** @param text a status to show on the update row, or null for its normal label. */
    fun setUpdateText(text: String?) {
        update.text = text ?: "Check for updates (this is version ${BuildConfig.VERSION_NAME})"
    }

    fun setStats(text: String) { stats.text = text }
    fun focusFirst() { (if (bar.available) barRow else region).requestFocus() }
    fun focusCrt() { crtMode.requestFocus() }
}
