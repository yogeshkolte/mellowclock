package app.mellowclock

import app.mellowclock.diagnostics.EventLog
import app.mellowclock.model.AlarmState
import app.mellowclock.model.AlarmStoreFile
import app.mellowclock.model.MellowAlarm
import app.mellowclock.model.Weekday
import app.mellowclock.scheduling.AlarmScheduling
import app.mellowclock.scheduling.Reconciler
import app.mellowclock.sounds.BundledSound
import app.mellowclock.sounds.SoundLibrary
import app.mellowclock.storage.AlarmStore
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** Shared helpers, named like the iOS `T` so the cases read the same. */
object T {
    val newYork: ZoneId = ZoneId.of("America/New_York")
    val london: ZoneId = ZoneId.of("Europe/London")
    val sydney: ZoneId = ZoneId.of("Australia/Sydney")
    val specDir = File(System.getProperty("mellow.specDir") ?: "../../spec")

    fun utc(s: String): Instant = Instant.parse(s)

    fun alarm(
        hour: Int, minute: Int, days: List<Weekday> = emptyList(), state: AlarmState = AlarmState.Armed,
        next: Instant? = null, sound: String = "birds", label: String? = null,
    ): MellowAlarm {
        val t = utc("2026-11-01T00:00:00Z")
        return MellowAlarm(UUID.randomUUID(), hour, minute, days, label, sound, state, null, next, t, t)
    }

    /** A valid 16-bit mono WAV header followed by a little silence. */
    fun wav(): ByteArray = ByteBuffer.allocate(44 + 200).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt(36 + 200); put("WAVE".toByteArray())
        put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(24_000); putInt(48_000); putShort(2); putShort(16)
        put("data".toByteArray()); putInt(200)
    }.array()
}

/** Records every call; can be told to fail. */
class FakeScheduler : AlarmScheduling {
    val scheduled = mutableMapOf<UUID, Instant>()
    val calls = mutableListOf<String>()
    var failSchedule = false
    var failCancel = false

    override fun schedule(id: UUID, triggerAt: Instant) {
        calls += "schedule $id"
        if (failSchedule) throw SecurityException("refused")
        scheduled[id] = triggerAt
    }

    override fun cancel(id: UUID) {
        calls += "cancel $id"
        if (failCancel) throw IllegalStateException("cancel failed")
        scheduled.remove(id)
    }
}

/** A store, log and sound library in a temporary folder. */
class Sandbox(dir: File, val now: Instant = T.utc("2026-11-30T15:00:00Z")) {
    val store = AlarmStore(File(dir, "alarms.json"))
    val log = EventLog(File(dir, "events.jsonl")) { now }
    val scheduler = FakeScheduler()

    /** Raw resource contents by name; null means the resource is missing. */
    val raw = mutableMapOf<String, ByteArray?>()
    val unreadable = mutableSetOf<String>()

    val bundled = listOf("birds", "ocean", "water", "chimes").map {
        BundledSound(it, it.replaceFirstChar(Char::uppercase), "", "mellow_${it}_v1", "PLACEHOLDER", "PLACEHOLDER")
    }.also { list -> list.forEach { raw[it.androidRaw] = T.wav() } }

    val library = SoundLibrary(bundled, { name ->
        if (name in unreadable) throw IOException("locked")
        raw[name]?.let(::ByteArrayInputStream)
    }, File(dir, "sounds"))

    val reconciler = Reconciler(store, library, scheduler, log, { now }, { T.newYork })
    val repository = AlarmRepository(store, library, scheduler, reconciler, { now }, { T.newYork })

    fun seed(vararg alarms: MellowAlarm) {
        store.load()
        store.replace(AlarmStoreFile(alarms = alarms.toList()))
    }

    fun alarm(id: UUID) = store.current.alarm(id)!!
}
