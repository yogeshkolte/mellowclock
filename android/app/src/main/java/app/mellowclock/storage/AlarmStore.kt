package app.mellowclock.storage

import app.mellowclock.model.AlarmStoreCodec
import app.mellowclock.model.AlarmStoreFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * `alarms.json` in device-protected storage, so the alarm path works before first unlock
 * (design file 47). Writes go to a temporary file that is then renamed over the old one.
 */
class AlarmStore(val file: File) {
    sealed class LoadException(message: String, cause: Throwable? = null) : Exception(message, cause) {
        class Unreadable(cause: Throwable) : LoadException("can't read ${cause.message}", cause)
        class Undecodable(cause: AlarmStoreCodec.DecodeException) : LoadException(cause.message ?: "undecodable", cause)
        class NewerSchema(val version: Int) : LoadException("schema version $version is newer than this app")
    }

    /** The last load failed, so saving would overwrite a file the app could not read. */
    class NotLoadedException : IOException("store not loaded")

    private val _state = MutableStateFlow(AlarmStoreFile.EMPTY)
    val state: StateFlow<AlarmStoreFile> = _state.asStateFlow()
    val current: AlarmStoreFile get() = _state.value

    @Volatile var isLoaded = false
        private set

    /**
     * Reads the file. A missing file is an empty store. A read error, a decode error or a newer
     * schema throws and leaves the file untouched.
     */
    @Synchronized
    fun load(): AlarmStoreFile {
        if (!file.exists()) {
            isLoaded = true
            _state.value = AlarmStoreFile.EMPTY
            return AlarmStoreFile.EMPTY
        }
        val bytes = try {
            file.readBytes()
        } catch (e: IOException) {
            isLoaded = false
            throw LoadException.Unreadable(e)
        }
        val decoded = try {
            AlarmStoreCodec.decode(bytes)
        } catch (e: AlarmStoreCodec.DecodeException) {
            isLoaded = false
            if (e is AlarmStoreCodec.DecodeException.NewerSchema) throw LoadException.NewerSchema(e.version)
            throw LoadException.Undecodable(e)
        }
        isLoaded = true
        _state.value = decoded
        return decoded
    }

    @Synchronized
    fun replace(newFile: AlarmStoreFile) {
        if (!isLoaded) throw NotLoadedException()
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(AlarmStoreCodec.encode(newFile))
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        _state.value = newFile
    }

    /** Applies [change] to the current content and saves it if anything changed. */
    @Synchronized
    fun update(change: (AlarmStoreFile) -> AlarmStoreFile) {
        val updated = change(current)
        if (updated != current) replace(updated)
    }
}
