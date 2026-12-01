package app.mellowclock.diagnostics

import app.mellowclock.model.AlarmStoreCodec
import app.mellowclock.model.Timestamps
import java.io.File
import java.time.Instant
import java.util.UUID

/**
 * The last 500 events in `events.jsonl` (design: Event log), in device-protected storage.
 * Nothing is sent anywhere; the user can export the file from Settings.
 */
class EventLog(val file: File, private val now: () -> Instant = Instant::now) {
    enum class Type(val code: String) {
        SCHEDULED("scheduled"), CANCELLED("cancelled"), SCHEDULE_FAILED("scheduleFailed"), FIRED("fired"),
        SOUND_CHECK("soundCheck"), BLOCKED("blocked"), DISMISSED("dismissed"), AUTO_STOPPED("autoStopped"),
        RECONCILE_ABORTED("reconcileAborted"),
    }

    private var lines: MutableList<String>? = null

    @Synchronized
    fun record(type: Type, alarmId: UUID? = null, soundId: String? = null, detail: String = "") {
        val all = load()
        all += "{\"ts\": ${AlarmStoreCodec.string(Timestamps.format(now()))}, \"type\": ${AlarmStoreCodec.string(type.code)}, " +
            "\"alarmId\": ${alarmId?.let { AlarmStoreCodec.string(it.toString().lowercase()) } ?: "null"}, " +
            "\"soundId\": ${soundId?.let(AlarmStoreCodec::string) ?: "null"}, " +
            "\"detail\": ${AlarmStoreCodec.string(detail)}}"
        while (all.size > CAPACITY) all.removeAt(0)
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(all.joinToString("\n", postfix = "\n"))
            tmp.renameTo(file)
        }
    }

    @Synchronized
    fun entries(): List<String> = load().toList()

    private fun load(): MutableList<String> =
        lines ?: (runCatching { file.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList()))
            .toMutableList().also { lines = it }

    companion object {
        const val CAPACITY = 500
    }
}
