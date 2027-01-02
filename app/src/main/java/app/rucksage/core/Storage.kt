package app.rucksage.core

import android.content.Context
import android.os.StatFs
import java.io.File
import java.util.Locale

/** Folders for content. Everything is in the app's storage, so no storage permission is needed. */
object Storage {
    fun zimDir(ctx: Context): File = dir(ctx, "zim")
    fun modelDir(ctx: Context): File = dir(ctx, "models")

    private fun dir(ctx: Context, name: String): File {
        val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        return File(base, name).apply { mkdirs() }
    }

    fun freeBytes(ctx: Context): Long = try {
        StatFs((ctx.getExternalFilesDir(null) ?: ctx.filesDir).path).availableBytes
    } catch (e: Exception) {
        -1
    }

    fun totalBytes(ctx: Context): Long = try {
        StatFs((ctx.getExternalFilesDir(null) ?: ctx.filesDir).path).totalBytes
    } catch (e: Exception) {
        -1
    }

    fun usedBy(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

/** "1.3 GB", with a comma where the language writes one */
fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "?"
    val locale = when (Lang.current) {
        Language.EN, Language.ZH, Language.HI, Language.BN, Language.AR -> Locale.ROOT
        else -> Locale.GERMAN
    }
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1000 && i < units.lastIndex) {
        v /= 1000
        i++
    }
    return if (i <= 1) String.format(locale, "%.0f %s", v, units[i])
    else String.format(locale, "%.1f %s", v, units[i])
}
