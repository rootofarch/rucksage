package app.rucksage.maps.pm

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

/** An area: one or more outlines (outer rings only, longitude/latitude in degrees). */
class Area(val polygons: List<DoubleArray>) {
    // Each outline as [lon0, lat0, lon1, lat1, ...]

    val minLon = polygons.minOf { p -> (p.indices step 2).minOf { p[it] } }
    val maxLon = polygons.maxOf { p -> (p.indices step 2).maxOf { p[it] } }
    val minLat = polygons.minOf { p -> (1 until p.size step 2).minOf { p[it] } }
    val maxLat = polygons.maxOf { p -> (1 until p.size step 2).maxOf { p[it] } }

    /** Is the point inside the area? (even-odd rule over all outlines) */
    fun contains(lon: Double, lat: Double): Boolean {
        if (lon < minLon || lon > maxLon || lat < minLat || lat > maxLat) return false
        var inside = false
        for (p in polygons) {
            val n = p.size / 2
            var j = n - 1
            for (i in 0 until n) {
                val xi = p[2 * i]
                val yi = p[2 * i + 1]
                val xj = p[2 * j]
                val yj = p[2 * j + 1]
                if ((yi > lat) != (yj > lat) && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) inside = !inside
                j = i
            }
        }
        return inside
    }

    companion object {
        fun bbox(west: Double, south: Double, east: Double, north: Double) =
            Area(listOf(doubleArrayOf(west, south, east, south, east, north, west, north)))

        val WORLD = bbox(-180.0, -85.05, 180.0, 85.05)
    }
}

/**
 * Finds which tiles cover an area, as sorted ranges of PMTiles tile numbers.
 *
 * Method: the area is drawn once on a grid of the zoom level [baseZoom]
 * (edges + inside). For higher zoom levels every tile belongs to it whose "ancestor"
 * is in the grid – thanks to the Hilbert curve this is one continuous range per grid cell.
 */
object TileCover {

    fun lonToX(lon: Double, z: Int): Double = (lon + 180.0) / 360.0 * (1 shl z)

    fun latToY(lat: Double, z: Int): Double {
        val l = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
        return (1.0 - ln(tan(l) + 1.0 / kotlin.math.cos(l)) / PI) / 2.0 * (1 shl z)
    }

    fun yToLat(y: Double, z: Int): Double {
        val n = PI - 2.0 * PI * y / (1 shl z)
        return Math.toDegrees(atan(sinh(n)))
    }

    /** Grid cells (x, y) on zoom level zb that touch the area. Result: Hilbert indices, sorted. */
    fun rasterize(area: Area, zb: Int): LongArray {
        val n = 1 shl zb
        val cells = HashSet<Long>()
        fun mark(x: Int, y: Int) {
            if (x in 0 until n && y in 0 until n) cells += (x.toLong() shl 32) or y.toLong()
        }

        for (poly in area.polygons) {
            val pts = poly.size / 2
            val xs = DoubleArray(pts) { lonToX(poly[2 * it], zb) }
            val ys = DoubleArray(pts) { latToY(poly[2 * it + 1], zb) }

            // 1) edges: split every edge into grid cells
            for (i in 0 until pts) {
                val j = (i + 1) % pts
                val x0 = xs[i]; val y0 = ys[i]; val x1 = xs[j]; val y1 = ys[j]
                val steps = (maxOf(kotlin.math.abs(x1 - x0), kotlin.math.abs(y1 - y0)) * 2).toInt() + 1
                for (s in 0..steps) {
                    val t = s.toDouble() / steps
                    mark(floor(x0 + (x1 - x0) * t).toInt(), floor(y0 + (y1 - y0) * t).toInt())
                }
            }

            // 2) inside: per row find the crossings in the middle of the row (even-odd rule)
            val yMin = floor(ys.min()).toInt().coerceAtLeast(0)
            val yMax = floor(ys.max()).toInt().coerceAtMost(n - 1)
            val crossings = DoubleArray(pts)
            for (row in yMin..yMax) {
                val cy = row + 0.5
                var k = 0
                for (i in 0 until pts) {
                    val j = (i + 1) % pts
                    val ya = ys[i]; val yb = ys[j]
                    if ((ya <= cy && yb > cy) || (yb <= cy && ya > cy)) {
                        crossings[k++] = xs[i] + (cy - ya) / (yb - ya) * (xs[j] - xs[i])
                    }
                }
                java.util.Arrays.sort(crossings, 0, k)
                var c = 0
                while (c + 1 < k) {
                    val from = floor(crossings[c]).toInt().coerceAtLeast(0)
                    val to = floor(crossings[c + 1]).toInt().coerceAtMost(n - 1)
                    for (x in from..to) mark(x, row)
                    c += 2
                }
            }
        }

        val out = LongArray(cells.size)
        var i = 0
        for (c in cells) {
            out[i++] = Pmtiles.hilbert(zb, c ushr 32, c and 0xffffffffL)
        }
        out.sort()
        return out
    }

    /**
     * Ranges [start, endExclusive) of tile numbers for the zoom levels minZoom..maxZoom.
     */
    fun cover(area: Area, minZoom: Int, maxZoom: Int, baseZoom: Int = BASE_ZOOM): List<LongArray> {
        val zb = minOf(baseZoom, maxZoom)
        return coverCells(rasterize(area, zb), zb, minZoom, maxZoom)
    }

    const val BASE_ZOOM = 12

    /** Like [cover], but for cells already on the grid (sorted Hilbert indices on zoom level zb). */
    fun coverCells(base: LongArray, zb: Int, minZoom: Int, maxZoom: Int): List<LongArray> {
        val ranges = ArrayList<LongArray>()
        for (z in minZoom..maxZoom) {
            val zr = ArrayList<LongArray>()
            if (z >= zb) {
                val shift = 2 * (z - zb)
                val zbase = Pmtiles.zoomBase(z)
                for (h in base) {
                    val s = zbase + (h shl shift)
                    zr += longArrayOf(s, s + (1L shl shift))
                }
            } else {
                // lower zoom level: parent tiles of the grid cells
                val shift = 2 * (zb - z)
                val zbase = Pmtiles.zoomBase(z)
                var last = -1L
                for (h in base) {
                    val p = h ushr shift
                    if (p != last) {
                        zr += longArrayOf(zbase + p, zbase + p + 1)
                        last = p
                    }
                }
            }
            ranges += merge(zr)
        }
        return merge(ranges)
    }

    /** Extent (west, south, east, north) of grid cells. */
    fun cellBounds(cells: LongArray, zb: Int): DoubleArray {
        var minX = Long.MAX_VALUE; var maxX = Long.MIN_VALUE; var minY = Long.MAX_VALUE; var maxY = Long.MIN_VALUE
        val base = Pmtiles.zoomBase(zb)
        for (h in cells) {
            val (_, x, y) = Pmtiles.idToZxy(base + h)
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        val n = (1L shl zb).toDouble()
        return doubleArrayOf(
            minX / n * 360.0 - 180.0, yToLat((maxY + 1).toDouble(), zb),
            (maxX + 1) / n * 360.0 - 180.0, yToLat(minY.toDouble(), zb),
        )
    }

    /**
     * Splits large areas into pieces so that planning fits into the phone's memory.
     * The pieces are continuous along the Hilbert curve, so they are compact on the map too.
     */
    fun chunks(area: Area, maxZoom: Int, maxTiles: Long = 2_000_000L): List<LongArray> {
        val zb = minOf(BASE_ZOOM, maxZoom)
        val cells = rasterize(area, zb)
        val perCell = 1L shl (2 * (maxZoom - zb))
        val size = maxOf(1L, maxTiles / perCell).toInt()
        if (cells.size <= size) return listOf(cells)
        val n = (cells.size + size - 1) / size
        val step = (cells.size + n - 1) / n
        return (0 until n).map { i -> cells.copyOfRange(i * step, minOf(cells.size, (i + 1) * step)) }.filter { it.isNotEmpty() }
    }

    /** Sorts and merges touching or overlapping ranges. */
    fun merge(input: List<LongArray>): List<LongArray> {
        if (input.isEmpty()) return input
        val sorted = input.sortedBy { it[0] }
        val out = ArrayList<LongArray>(sorted.size)
        var cur = sorted[0].copyOf()
        for (i in 1 until sorted.size) {
            val r = sorted[i]
            if (r[0] <= cur[1]) {
                if (r[1] > cur[1]) cur[1] = r[1]
            } else {
                out += cur
                cur = r.copyOf()
            }
        }
        out += cur
        return out
    }

    fun tileCount(ranges: List<LongArray>): Long = ranges.sumOf { it[1] - it[0] }
}
