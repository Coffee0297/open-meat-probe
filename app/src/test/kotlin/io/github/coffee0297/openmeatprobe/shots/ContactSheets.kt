package io.github.coffee0297.openmeatprobe.shots

import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Contact sheets: [perSheet] screens per image, about 1600 px wide, the file name under each screen. */
object ContactSheets {
    private const val TILE_W = 396
    private const val IMG_W = 384
    private const val CAPTION_H = 34
    private const val GAP = 8

    /**
     * Viewport shots (all the same height) go in a grid of 4 per row, 8 per sheet; with [fitHeight] false the tiles are
     * scaled to the tile width instead, so tall full-height shots stay readable (4 per sheet, one row).
     */
    fun build(files: List<File>, outDir: File, prefix: String, perSheet: Int, fitHeight: Boolean) {
        files.chunked(perSheet).forEachIndexed { i, chunk ->
            val images = chunk.map { ImageIO.read(it) }
            val scaled = images.map { img ->
                var w = IMG_W
                var h = (img.height.toDouble() * w / img.width).toInt()
                if (fitHeight && h > 845) { h = 845; w = (img.width.toDouble() * h / img.height).toInt() }
                Triple(img, w, h)
            }
            val cols = 4
            val rows = (chunk.size + cols - 1) / cols
            val rowH = IntArray(rows) { r -> (0 until cols).mapNotNull { c -> scaled.getOrNull(r * cols + c)?.third }.maxOrNull() ?: 0 }
            val sheet = BufferedImage(cols * TILE_W + GAP, rowH.sum() + rows * (CAPTION_H + GAP) + GAP, BufferedImage.TYPE_INT_RGB)
            val g = sheet.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.color = Color(0x55, 0x55, 0x55); g.fillRect(0, 0, sheet.width, sheet.height)
            g.font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
            for ((k, t) in scaled.withIndex()) {
                val r = k / cols; val c = k % cols
                val x = GAP + c * TILE_W
                val y = GAP + rowH.take(r).sum() + r * (CAPTION_H + GAP)
                g.drawImage(t.first.getScaledInstance(t.second, t.third, java.awt.Image.SCALE_SMOOTH), x, y, null)
                g.color = Color.WHITE
                val name = chunk[k].name
                // split long names over two lines at an underscore so nothing is cut off
                val lines = if (g.fontMetrics.stringWidth(name) <= IMG_W) listOf(name) else {
                    val cut = name.lastIndexOf('_', name.length / 2 + 4).takeIf { it > 0 } ?: name.length / 2
                    listOf(name.substring(0, cut + 1), name.substring(cut + 1))
                }
                lines.forEachIndexed { li, s -> g.drawString(s, x, y + t.third + 14 + li * 14) }
            }
            g.dispose()
            ImageIO.write(sheet, "png", File(outDir, "${prefix}_${i + 1}.png"))
        }
    }
}
