// The Tile's layout (0.1.8-dev): the approved mock-ups (document 40, assets/tile-mockups) built with
// Jetpack ProtoLayout's basic elements (decision T3: a custom design matching the app, not the
// system's Material style). Every position and size is the mock-up's, as a fraction of the screen
// width, so the Tile looks the same on 432, 480 and 498 px watches. Colours are the app's Palette
// (ui/Style.kt). Text sizes are sp, so they follow the watch's font-size setting; the line boxes
// grow with it so nothing is cut off. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.FontStyle
import androidx.wear.protolayout.LayoutElementBuilders.Image
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.ModifiersBuilders
import io.github.shanebl030glitch.rbsbweather.sync.WarningLevel
import kotlin.math.max

object TileLayout {
    // Sizes from the mock-ups (fractions of the screen width W, or dp).
    const val HERO_ICON = 0.23f
    const val HERO_ICON_NOTE = 0.20f
    const val STATUS_ICON = 0.25f
    const val HOUR_ICON_DP = 17f
    /** Below this width (dp), or above this font scale, the hour strip has 3 columns instead of 4. */
    const val NARROW_DP = 200f
    const val LARGE_FONT = 1.15f
    /** The width the mock-ups were drawn for (432 px at density 2). */
    const val DESIGN_DP = 216f
    /** How far neighbouring line boxes may overlap (their text doesn't fill them). */
    const val OVERLAP_DP = 6f

    // The app's colours (ui/Style.kt Palette).
    private const val TEXT = 0xFFFFFFFF.toInt()
    private const val SOFT = 0xFFDDE3EA.toInt()
    private const val QUIET = 0xFFA9B3C2.toInt()
    private const val ACCENT = 0xFF9FC6FF.toInt()
    private const val AMBER = 0xFFE7A93B.toInt()
    private const val EXPIRED = 0xFFE2453C.toInt()
    private const val CARD = 0xFF1B1F27.toInt()

    fun hourCount(widthDp: Float, fontScale: Float): Int = if (widthDp >= NARROW_DP && fontScale <= LARGE_FONT) 4 else 3

    /** The picture ids a frame uses (TileIcons draws them). */
    fun imageIds(f: TileFrame): Set<String> = when (f.state) {
        TileState.NO_DATA -> setOf(TileIcons.PHONE)
        TileState.EXPIRED -> setOf(TileIcons.dimId(f.code, f.isDay))
        else -> buildSet {
            add(TileIcons.heroId(f.code, f.isDay))
            if (f.warning == null) f.hours.forEach { add(TileIcons.smallId(it.code, it.isDay)) }
        }
    }

    /** The whole Tile for one frame: [w] the screen width in dp, [fs] the font scale. */
    fun root(f: TileFrame, w: Float, fs: Float, open: ActionBuilders.LaunchAction): LayoutElement {
        val stack = Stack(fs)
        val note = f.note != null
        stack.add((if (note) 0.14f else 0.155f) * w, 20f * fs, text(f.place, 14f, ACCENT, bold = true, boxW = 0.62f * w, boxH = 20f * fs))
        when (f.state) {
            TileState.NO_DATA, TileState.EXPIRED -> {
                val isz = STATUS_ICON * w
                val id = if (f.state == TileState.NO_DATA) TileIcons.PHONE else TileIcons.dimId(f.code, f.isDay)
                stack.add(0.30f * w + isz / 2, isz, image(id, isz))
                val y1 = 0.63f * w
                val head = if (f.state == TileState.NO_DATA) TEXT else EXPIRED
                f.lines.getOrNull(0)?.let { stack.add(y1, 19f * fs, text(it, 15f, head, bold = true, boxW = 0.80f * w, boxH = 19f * fs)) }
                f.lines.getOrNull(1)?.let { stack.add(y1 + 19f * fs, 17f * fs, text(it, 13f, SOFT, boxW = 0.80f * w, boxH = 17f * fs)) }
                f.lines.getOrNull(2)?.let { stack.add(y1 + 36f * fs, 17f * fs, text(it, 13f, SOFT, boxW = 0.74f * w, boxH = 17f * fs)) }
            }
            else -> {
                f.note?.let { stack.add(0.208f * w, 16f * fs, text(it, 12f, AMBER, boxW = 0.70f * w, boxH = 16f * fs)) }
                val isz = (if (note) HERO_ICON_NOTE else HERO_ICON) * w
                // The approved size is for 216 dp and wider (432 px watches and up); a narrower screen
                // gets a proportionally smaller temperature so the lines below keep their places.
                val k = minOf(1f, w / DESIGN_DP)
                val heroH = max(isz, 48f * fs * k)
                stack.add((if (note) 0.35f else 0.335f) * w, heroH, hero(f, isz, heroH, w, 40f * k))
                stack.add(0.478f * w, 19f * fs, text(f.condition, 14f, SOFT, boxW = 0.74f * w, boxH = 19f * fs))
                // With a large font (over 1.15x) there isn't room for every line on a round screen:
                // the high and low line is left out (the app shows it); everything else stays.
                if (fs <= LARGE_FONT) f.highLow?.let { stack.add(0.552f * w, 17f * fs, text(it, 13f, SOFT, boxW = 0.70f * w, boxH = 17f * fs)) }
                val cardTop = 0.612f * w
                val warning = f.warning
                if (warning != null) {
                    val h = 5f + 32f * fs + 5f
                    stack.add(cardTop + h / 2, h, warningCard(warning, fs))
                } else if (f.hours.isNotEmpty()) {
                    val h = 5f + 14f * fs + 1f + max(HOUR_ICON_DP, 17f * fs) + 5f
                    stack.add(cardTop + h / 2, h, hourCard(f.hours, fs))
                }
                f.updated?.let { stack.add(0.878f * w, 16f * fs, text(it, 12f, if (f.updatedOld) AMBER else QUIET, boxW = 0.60f * w, boxH = 16f * fs)) }
            }
        }
        return Box.Builder()
            .setWidth(expand()).setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_TOP)
            .setModifiers(ModifiersBuilders.Modifiers.Builder()
                .setClickable(ModifiersBuilders.Clickable.Builder().setId("open").setOnClick(open).build())
                .setSemantics(ModifiersBuilders.Semantics.Builder().setContentDescription(describe(f)).build())
                .build())
            .also { stack.placeInto(it) }
            .build()
    }

    /** What a screen reader says for the Tile. */
    fun describe(f: TileFrame): String = when (f.state) {
        TileState.NO_DATA, TileState.EXPIRED -> (listOf(f.place) + f.lines).joinToString(". ")
        else -> listOfNotNull(f.place, f.note, "${f.temperature}, ${f.condition}", f.highLow?.replace("H ", "High ")?.replace("L ", "low "),
            f.warning?.let { "${it.heading}: ${it.detail}" }, f.updated, "Tap to open RBSB-Weather").joinToString(". ")
    }

    // ---------------------------------------------------------------- pieces

    private fun hero(f: TileFrame, isz: Float, h: Float, w: Float, tempSp: Float): LayoutElement =
        Box.Builder().setWidth(dp(w)).setHeight(dp(h))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(Row.Builder().setWidth(wrap()).setHeight(wrap())
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                .addContent(image(TileIcons.heroId(f.code, f.isDay), isz))
                .addContent(Spacer.Builder().setWidth(dp(4f)).build())
                .addContent(Text.Builder().setText(f.temperature).setMaxLines(1).setFontStyle(font(tempSp, TEXT, bold = true)).build())
                .build())
            .build()

    private fun hourCard(hours: List<TileHour>, fs: Float): LayoutElement {
        val colW = if (hours.size >= 4) 41f else 46f
        val cardW = colW * hours.size + 12f
        val timeH = 14f * fs; val rowH = max(HOUR_ICON_DP, 17f * fs)
        val h = 5f + timeH + 1f + rowH + 5f
        val row = Row.Builder().setWidth(wrap()).setHeight(dp(h)).setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
        for (hr in hours) {
            row.addContent(Column.Builder().setWidth(dp(colW)).setHeight(dp(h))
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .addContent(Spacer.Builder().setHeight(dp(5f)).build())
                .addContent(text(hr.label, 12f, QUIET, boxW = colW, boxH = timeH))
                .addContent(Spacer.Builder().setHeight(dp(1f)).build())
                .addContent(Box.Builder().setWidth(dp(colW)).setHeight(dp(rowH))
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                    .addContent(Row.Builder().setWidth(wrap()).setHeight(wrap())
                        .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                        .addContent(image(TileIcons.smallId(hr.code, hr.isDay), HOUR_ICON_DP))
                        .addContent(Spacer.Builder().setWidth(dp(2f)).build())
                        .addContent(Text.Builder().setText(hr.temp).setMaxLines(1).setFontStyle(font(13f, TEXT, bold = true)).build())
                        .build())
                    .build())
                .build())
        }
        return card(cardW, h, CARD, row.build())
    }

    private fun warningCard(wn: TileWarning, fs: Float): LayoutElement {
        val cardW = 41f * 4 + 12f
        val (bg, fg) = when (wn.level) {
            WarningLevel.RED -> 0xFFD7392F.toInt() to 0xFFFFFFFF.toInt()
            else -> 0xFFF39A2B.toInt() to 0xFF1B1200.toInt()            // ORANGE, as the phone and the app show it
        }
        val lineH = 16f * fs
        val h = 5f + 2 * lineH + 5f
        val col = Column.Builder().setWidth(dp(cardW)).setHeight(dp(h))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(Spacer.Builder().setHeight(dp(5f)).build())
            .addContent(text(wn.heading, 12f, fg, bold = true, boxW = cardW - 24f, boxH = lineH))
            .addContent(text(wn.detail, 12f, fg, boxW = cardW - 24f, boxH = lineH))
            .build()
        return card(cardW, h, bg, col)
    }

    private fun card(w: Float, h: Float, color: Int, content: LayoutElement): LayoutElement =
        Box.Builder().setWidth(dp(w)).setHeight(dp(h))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(ModifiersBuilders.Modifiers.Builder()
                .setBackground(ModifiersBuilders.Background.Builder().setColor(argb(color))
                    .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(h / 2)).build()).build())
                .build())
            .addContent(content)
            .build()

    private fun image(id: String, sizeDp: Float): LayoutElement =
        Image.Builder().setResourceId(id).setWidth(dp(sizeDp)).setHeight(dp(sizeDp)).build()

    private fun font(size: Float, color: Int, bold: Boolean = false): FontStyle =
        FontStyle.Builder().setSize(sp(size)).setColor(argb(color))
            .setWeight(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
            .build()

    /** One line of text, centred in a box of the given size, shortened with "…" if too long. */
    private fun text(s: String, size: Float, color: Int, bold: Boolean = false, boxW: Float, boxH: Float): LayoutElement =
        Box.Builder().setWidth(dp(boxW)).setHeight(dp(boxH))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(Text.Builder().setText(s).setMaxLines(1)
                .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE)     // also a single word wider than its box
                .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
                .setFontStyle(font(size, color, bold)).build())
            .build()

    /**
     * Places boxes on the screen at the mock-up's positions (each centred on its line), as layers
     * of the root box with a top padding, so neighbouring line boxes may overlap a little as the
     * mock-up's lines do. A box overlapping the one above by more than [OVERLAP_DP] (a large font,
     * a narrow screen) is moved down instead, so text never runs into text.
     */
    private class Stack(private val fs: Float) {
        private val items = ArrayList<Triple<Float, Float, LayoutElement>>()
        fun add(centreY: Float, height: Float, e: LayoutElement) { items += Triple(centreY - height / 2, height, e) }
        fun placeInto(root: Box.Builder) {
            var bottom = 0f
            for ((top, h, e) in items.sortedBy { it.first }) {
                // Lines may overlap a little at the normal font size (as in the mock-up); with a
                // larger font they never do.
                val t = max(top, bottom - (if (fs > 1.05f) 0f else OVERLAP_DP))
                root.addContent(Box.Builder().setWidth(expand()).setHeight(wrap())
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_TOP)
                    .setModifiers(ModifiersBuilders.Modifiers.Builder()
                        .setPadding(ModifiersBuilders.Padding.Builder().setTop(dp(t)).build()).build())
                    .addContent(e)
                    .build())
                bottom = t + h
            }
        }
    }
}
