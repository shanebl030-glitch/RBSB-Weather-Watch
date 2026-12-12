// The Tile's pictures (0.1.8-dev): the app's own weather icon drawing (scene/Icons.kt weatherIcon,
// unchanged), frozen at one moment because a Tile doesn't animate, drawn into small PNG images at
// the watch's pixel density. Each image has an id that says what it shows, so a resources request
// can be answered from the ids alone (also after the app's process has been restarted):
//   h_<code>_<d|n>  the large icon next to the temperature
//   s_<code>_<d|n>  an icon in the hour strip
//   x_<code>_<d|n>  the dimmed icon of the "Weather out of date" layout
//   phone           the phone picture of the "No weather yet" layout
// <code> is the weather code, or "u" when there is none. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.tile

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.shanebl030glitch.rbsbweather.scene.weatherIcon
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

object TileIcons {
    /** The icon's animation moment: the sun's rays a little turned, rain part-way down. */
    const val ICON_T = 0.35
    const val PHONE = "phone"

    data class Picture(val png: ByteArray, val sizePx: Int)

    fun heroId(code: Int?, isDay: Boolean) = id("h", code, isDay)
    fun smallId(code: Int?, isDay: Boolean) = id("s", code, isDay)
    fun dimId(code: Int?, isDay: Boolean) = id("x", code, isDay)
    private fun id(kind: String, code: Int?, isDay: Boolean) = "${kind}_${code ?: "u"}_${if (isDay) "d" else "n"}"

    /**
     * The resources version for a set of ids at a density and screen width: changes exactly when
     * the pictures would, so the watch only fetches pictures again when something new is needed.
     */
    fun version(ids: Collection<String>, density: Float, widthDp: Float): String {
        val key = "1|$density|$widthDp|" + ids.sorted().joinToString(",")
        val d = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        return "t1-" + d.take(8).joinToString("") { "%02x".format(it) }
    }

    /** The size in dp an id is drawn at (TileLayout uses the same sizes). */
    fun sizeDp(id: String, widthDp: Float): Float = when {
        id == PHONE -> TileLayout.STATUS_ICON * widthDp
        id.startsWith("h_") -> TileLayout.HERO_ICON * widthDp
        id.startsWith("x_") -> TileLayout.STATUS_ICON * widthDp
        else -> TileLayout.HOUR_ICON_DP
    }

    /** The picture for an id, or null for an id this app doesn't make. */
    fun picture(id: String, density: Float, widthDp: Float): Picture? {
        val px = (sizeDp(id, widthDp) * density).toInt().coerceIn(8, 512)
        val draw: DrawScope.() -> Unit = when {
            id == PHONE -> { { phone(px.toFloat()) } }
            else -> {
                val parts = id.split("_")
                if (parts.size != 3 || parts[0] !in setOf("h", "s", "x")) return null
                val code = if (parts[1] == "u") null else parts[1].toIntOrNull() ?: return null
                val day = parts[2] == "d"
                val dim = parts[0] == "x"
                ({
                    weatherIcon(Rect(0f, 0f, px.toFloat(), px.toFloat()), code, day, ICON_T)
                    if (dim) drawRect(Color.Black.copy(alpha = 0.55f), blendMode = BlendMode.SrcAtop)
                })
            }
        }
        val img = ImageBitmap(px, px)
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(img), Size(px.toFloat(), px.toFloat()), draw)
        val out = ByteArrayOutputStream()
        img.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
        return Picture(out.toByteArray(), px)
    }

    /** The "No weather yet" picture: a phone outline in a dark circle, as in the approved mock-up. */
    private fun DrawScope.phone(px: Float) {
        val c = Offset(px / 2, px / 2)
        drawCircle(Color(0xFF1B1F27), px * 0.46f, c)
        val w = px * 0.28f; val h = px * 0.52f
        val quiet = Color(0xFFA9B3C2)
        drawRoundRect(quiet, Offset(c.x - w / 2, px * 0.24f), Size(w, h), CornerRadius(px * 0.056f), style = Stroke(px * 0.041f))
        drawCircle(quiet, px * 0.03f, Offset(c.x, px * 0.68f))
    }
}
