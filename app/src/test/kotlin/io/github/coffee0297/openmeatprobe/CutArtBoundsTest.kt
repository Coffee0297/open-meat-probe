package io.github.coffee0297.openmeatprobe

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import io.github.coffee0297.openmeatprobe.ui.CutArt
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The drawings have wide transparent margins, so the app shows only the part that has paint (`CutArt.crop`).
 * This test measures every drawing and fails with the table to paste when `CutArt` is out of date.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CutArtBoundsTest {
    /** Faint shadow pixels count as paint: only the practically invisible (alpha 4 or less) rim is left out. */
    private val ALPHA_MIN = 4

    private fun measure(res: Int): List<Int> {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val bmp = BitmapFactory.decodeResource(ctx.resources, res)
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h); bmp.getPixels(px, 0, w, 0, 0, w, h)
        var l = w; var t = h; var r = -1; var b = -1
        for (y in 0 until h) for (x in 0 until w) if ((px[y * w + x] ushr 24) > ALPHA_MIN) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y }
        return listOf(w, h, l, t, r + 1, b + 1)
    }

    @Test fun table_matches_the_drawings() {
        val lines = CutArt.keys.sorted().map { k ->
            val m = measure(CutArt.res(k)!!)
            // fractions of the image, in thousandths, with a small margin (the faint ground shadow is part of the picture)
            val pad = 10
            fun f(v: Int, size: Int) = v * 1000 / size
            val l = maxOf(0, f(m[2], m[0]) - pad); val t = maxOf(0, f(m[3], m[1]) - pad)
            val r = minOf(1000, f(m[4], m[0]) + pad); val b = minOf(1000, f(m[5], m[1]) + pad)
            "        \"$k\" to intArrayOf($l, $t, $r, $b, ${m[0]}, ${m[1]}),"
        }
        val actual = lines.joinToString("\n")
        val expected = CutArt.keys.sorted().joinToString("\n") { k -> val c = CutArt.cropTable(k); "        \"$k\" to intArrayOf(${c.joinToString(", ")})," }
        println("CUT TABLE\n$actual\nEND TABLE")
        assertEquals("CutArt.crop table is out of date; paste the table printed above", actual, expected)
    }
}
