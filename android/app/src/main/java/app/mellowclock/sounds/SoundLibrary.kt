package app.mellowclock.sounds

import app.mellowclock.model.BlockedReason
import app.mellowclock.model.ImportedSound
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/** One bundled sound, from the bundled copy of `spec/sound_catalog.json`. */
data class BundledSound(
    val id: String,
    val displayName: String,
    /** The line under the name in the sound picker. */
    val subtitle: String,
    val androidRaw: String,
    val licence: String,
    val source: String,
) {
    companion object {
        fun parseCatalog(json: String): List<BundledSound> =
            (Json.parseToJsonElement(json) as JsonArray).map {
                val o = it as JsonObject
                fun s(k: String) = o.getValue(k).jsonPrimitive.content
                BundledSound(s("id"), s("displayName"), s("subtitle"), s("androidRaw"), s("licence"), s("source"))
            }
    }
}

/** The four sound states, checked in this order (design: Sound check). */
sealed class SoundAvailability {
    data object Absent : SoundAvailability()
    data object Invalid : SoundAvailability()
    data class Unreadable(val why: String) : SoundAvailability()
    data object Available : SoundAvailability()

    val blockedReason: BlockedReason?
        get() = when (this) {
            Absent -> BlockedReason.ABSENT
            Invalid -> BlockedReason.INVALID
            else -> null
        }
}

/** Where a sound plays from. */
sealed class PlaybackSource {
    data class Raw(val name: String) : PlaybackSource()
    data class FileSource(val file: File) : PlaybackSource()
}

/**
 * Bundled sounds play from `res/raw` (always readable, even before first unlock). Imported
 * sounds (v1.1) live in device-protected `files/sounds/` (design file 49).
 *
 * @param openRaw opens a raw resource by name, or returns null if there is none.
 */
class SoundLibrary(
    val bundled: List<BundledSound>,
    private val openRaw: (String) -> InputStream?,
    val importedDir: File,
) {
    fun bundledSound(id: String): BundledSound? = bundled.firstOrNull { it.id == id }

    fun displayName(id: String, imported: List<ImportedSound>): String? =
        bundledSound(id)?.displayName ?: importedSound(id, imported)?.displayName

    fun playbackSource(id: String, imported: List<ImportedSound>): PlaybackSource? {
        bundledSound(id)?.let { return PlaybackSource.Raw(it.androidRaw) }
        importedSound(id, imported)?.let { return PlaybackSource.FileSource(File(importedDir, it.fileName)) }
        return null
    }

    /** Existence first, then zero bytes or a bad WAV header, then any other error. */
    fun check(id: String, imported: List<ImportedSound>): SoundAvailability {
        return when (val src = playbackSource(id, imported) ?: return SoundAvailability.Absent) {
            is PlaybackSource.Raw -> try {
                val stream = openRaw(src.name) ?: return SoundAvailability.Absent
                stream.use { headerState(it) }
            } catch (e: IOException) {
                SoundAvailability.Unreadable(e.toString())
            } catch (e: SecurityException) {
                SoundAvailability.Unreadable(e.toString())
            }
            is PlaybackSource.FileSource -> {
                val f = src.file
                // Checked with exists(), not by catching a read error.
                if (!f.exists()) return SoundAvailability.Absent
                try {
                    if (f.length() == 0L) return SoundAvailability.Invalid
                    f.inputStream().use { headerState(it) }
                } catch (e: FileNotFoundException) {
                    SoundAvailability.Unreadable(e.toString())
                } catch (e: IOException) {
                    SoundAvailability.Unreadable(e.toString())
                } catch (e: SecurityException) {
                    SoundAvailability.Unreadable(e.toString())
                }
            }
        }
    }

    private fun headerState(stream: InputStream): SoundAvailability {
        val header = stream.readNBytes(64)
        if (header.isEmpty()) return SoundAvailability.Invalid
        return if (isWavHeader(header)) SoundAvailability.Available else SoundAvailability.Invalid
    }

    private fun importedSound(id: String, list: List<ImportedSound>) =
        list.firstOrNull { it.id.toString().equals(id, ignoreCase = true) }

    companion object {
        const val DEFAULT_SOUND_ID = "guitar"

        /** RIFF/WAVE with a `fmt ` chunk first, 16-bit PCM. */
        fun isWavHeader(b: ByteArray): Boolean {
            if (b.size < 36) return false
            fun ascii(from: Int) = String(b, from, 4, Charsets.US_ASCII)
            fun u16(i: Int) = (b[i].toInt() and 0xff) or ((b[i + 1].toInt() and 0xff) shl 8)
            return ascii(0) == "RIFF" && ascii(8) == "WAVE" && ascii(12) == "fmt " && u16(20) == 1 && u16(22) >= 1 && u16(34) == 16
        }
    }
}
