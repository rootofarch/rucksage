package app.rucksage.nature

import kotlin.math.max
import kotlin.math.min

/** Flaws of a photo that can be detected. Limits measured with benchmark/9_photo_quality.py. */
enum class PhotoQuality {
    BLURRY, DARK;

    companion object {
        /** Side length to which the centre crop is shrunk */
        const val SIDE = 224
        const val BLUR_BELOW = 60.0
        const val DARK_BELOW = 30.0

        /** [px]: ARGB of the whole photo */
        fun check(px: IntArray, w: Int, h: Int): PhotoQuality? {
            val (sharp, light) = measure(px, w, h)
            return if (light < DARK_BELOW) DARK else if (sharp < BLUR_BELOW) BLURRY else null
        }

        /** Sharpness (variance of the Laplace filter) and brightness (0–255) in the centre square */
        fun measure(px: IntArray, w: Int, h: Int): Pair<Double, Double> {
            val q = min(w, h)
            val x0 = (w - q) / 2
            val y0 = (h - q) / 2
            val n = min(SIDE, q)
            val g = DoubleArray(n * n)
            for (y in 0 until n) for (x in 0 until n) {
                // Area mean like PIL.Image.BOX
                val ya = y0 + y * q / n
                val yb = max(ya + 1, y0 + (y + 1) * q / n)
                val xa = x0 + x * q / n
                val xb = max(xa + 1, x0 + (x + 1) * q / n)
                var s = 0.0
                for (yy in ya until yb) for (xx in xa until xb) {
                    val c = px[yy * w + xx]
                    s += 0.299 * (c shr 16 and 255) + 0.587 * (c shr 8 and 255) + 0.114 * (c and 255)
                }
                g[y * n + x] = s / ((yb - ya) * (xb - xa))
            }
            var sum = 0.0
            var sq = 0.0
            var k = 0
            for (y in 1 until n - 1) for (x in 1 until n - 1) {
                val i = y * n + x
                val l = g[i - 1] + g[i + 1] + g[i - n] + g[i + n] - 4 * g[i]
                sum += l
                sq += l * l
                k++
            }
            if (k == 0) return 0.0 to g.average()
            val m = sum / k
            return (sq / k - m * m) to g.average()
        }
    }
}
