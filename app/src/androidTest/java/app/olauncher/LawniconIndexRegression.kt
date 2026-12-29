package app.olauncher

import android.content.Context
import android.graphics.Color
import app.olauncher.helper.IconManager
import app.olauncher.helper.LawniconIndex
import com.caverock.androidsvg.SVG

fun main() = runLawniconIndexRegression()

fun runLawniconIndexRegression() {
    val index = LawniconIndex(linkedMapOf(
        "alpha/First" to "first", "alphabet/Main" to "other",
        "alpha/Second" to "second", "beta/Main" to "beta"
    ))
    check(index.drawableFor("alpha", "Second") == "second")
    check(index.drawableFor("alpha", "Unknown") == "first")
    check(index.drawableFor("alpha", null) == "first")
    check(index.drawableFor("alphabet", null) == "other")
    check(index.drawableFor("missing", "First") == null)
    println("PASS: exact Lawnicon match, first package fallback, package boundaries and absent package")
}

fun runLawniconRenderingRegression(context: Context) {
    val assets = listOf(
        "lawnicons/svgs/whatsapp.svg",
        "lawnicons/svgs/google_gemini.svg",
        "lawnicons/svgs/mr_gun.svg",
        "lawnicons/svgs/quick_cursor.svg",
        "lawnicons/svgs/clockify.svg",
        "lawnicons/svgs/yazio.svg",
    )
    val sizes = listOf(96, 132, 240)
    for (assetPath in assets) {
        for (size in sizes) {
            val svg = context.assets.open(assetPath).use { SVG.getFromInputStream(it) }
            val bitmap = IconManager.renderLawniconBitmap(svg, size)
            try {
                check(bitmap.width == size && bitmap.height == size) {
                    "$assetPath rendered ${bitmap.width}x${bitmap.height}, expected ${size}x$size"
                }
                val pixels = IntArray(size * size)
                bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
                var minX = size
                var minY = size
                var maxX = -1
                var maxY = -1
                for (y in 0 until size) {
                    val rowOffset = y * size
                    for (x in 0 until size) {
                        if (Color.alpha(pixels[rowOffset + x]) > 0) {
                            if (x < minX) minX = x
                            if (x > maxX) maxX = x
                            if (y < minY) minY = y
                            if (y > maxY) maxY = y
                        }
                    }
                }
                check(minX <= maxX && minY <= maxY) {
                    "$assetPath at ${size}px rendered empty"
                }
                val minMargin = (size * 0.04f).toInt()
                val maxBound = (size * 0.96f).toInt()
                check(minX >= minMargin && minY >= minMargin && maxX <= maxBound && maxY <= maxBound) {
                    "$assetPath at ${size}px clipped or too close to edge: [$minX..$maxX, $minY..$maxY]"
                }
                val minSpan = (size * 0.60f).toInt()
                // The cursor artwork is intentionally wider than it is tall.
                val minVerticalSpan = if (assetPath.endsWith("/quick_cursor.svg")) (size * 0.50f).toInt() else minSpan
                check((maxX - minX) >= minSpan && (maxY - minY) >= minVerticalSpan) {
                    "$assetPath at ${size}px underscaled: span=${maxX - minX}x${maxY - minY} (<$minSpan)"
                }
            } finally {
                bitmap.recycle()
            }
        }
    }
}
