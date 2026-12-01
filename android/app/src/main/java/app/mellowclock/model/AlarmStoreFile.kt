package app.mellowclock.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.util.UUID

/**
 * Reads and writes `alarms.json` in the exact encoding from PARITY.md (PAR-10). The encoder is
 * hand-written so both apps produce identical bytes; kotlinx-serialization only parses.
 */
object AlarmStoreCodec {
    sealed class DecodeException(message: String) : Exception(message) {
        class NotJson : DecodeException("not JSON")
        class Missing(key: String) : DecodeException("missing $key")
        class BadValue(key: String) : DecodeException("bad value for $key")
        class NewerSchema(val version: Int) : DecodeException("schema version $version is newer than this app")
    }

    // Encoding

    fun encode(file: AlarmStoreFile): ByteArray {
        val out = StringBuilder("{\n")
        out.append("  \"schemaVersion\": ${file.schemaVersion},\n")
        out.append("  \"alarms\": ").append(array(file.alarms.map(::alarmFields))).append(",\n")
        out.append("  \"sounds\": ").append(array(file.sounds.map(::soundFields))).append("\n")
        out.append("}\n")
        return out.toString().toByteArray(Charsets.UTF_8)
    }

    private fun array(objects: List<List<Pair<String, String>>>): String {
        if (objects.isEmpty()) return "[]"
        return objects.joinToString(",\n", prefix = "[\n", postfix = "\n  ]") { fields ->
            fields.joinToString(",\n", prefix = "    {\n", postfix = "\n    }") { (k, v) -> "      \"$k\": $v" }
        }
    }

    private fun alarmFields(a: MellowAlarm) = listOf(
        "id" to string(a.id.toString().lowercase()),
        "hour" to a.hour.toString(),
        "minute" to a.minute.toString(),
        "repeatDays" to a.repeatDays.sorted().joinToString(", ", "[", "]") { string(it.code) },
        "label" to (a.label?.let(::string) ?: "null"),
        "soundId" to string(a.soundId),
        "state" to string(a.state.code),
        "blockedReason" to (a.state.blockedReason?.let { string(it.code) } ?: "null"),
        "blockedSoundName" to (a.blockedSoundName?.let(::string) ?: "null"),
        "nextFireAt" to (a.nextFireAt?.let { string(Timestamps.format(it)) } ?: "null"),
        "createdAt" to string(Timestamps.format(a.createdAt)),
        "updatedAt" to string(Timestamps.format(a.updatedAt)),
    )

    private fun soundFields(s: ImportedSound) = listOf(
        "id" to string(s.id.toString().lowercase()),
        "displayName" to string(s.displayName),
        "fileName" to string(s.fileName),
        "durationMs" to s.durationMs.toString(),
        "createdAt" to string(Timestamps.format(s.createdAt)),
    )

    /** Escapes only `"`, `\` and control characters; non-ASCII stays UTF-8 and `/` is not escaped. */
    fun string(s: String): String {
        val out = StringBuilder("\"")
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == '\n' -> out.append("\\n")
                c == '\t' -> out.append("\\t")
                c.code < 0x20 -> out.append(String.format("\\u%04x", c.code))
                else -> out.append(c)
            }
            i++
        }
        return out.append('"').toString()
    }

    // Decoding

    fun decode(bytes: ByteArray): AlarmStoreFile {
        val root = runCatching { Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) }.getOrNull() as? JsonObject
            ?: throw DecodeException.NotJson()
        val version = (root["schemaVersion"] as? JsonPrimitive)?.intOrNull ?: throw DecodeException.Missing("schemaVersion")
        if (version > AlarmStoreFile.CURRENT_SCHEMA_VERSION) throw DecodeException.NewerSchema(version)
        val alarms = root["alarms"] as? JsonArray ?: throw DecodeException.Missing("alarms")
        val sounds = root["sounds"] as? JsonArray ?: throw DecodeException.Missing("sounds")
        return AlarmStoreFile(
            version,
            alarms.map { alarm(it as? JsonObject ?: throw DecodeException.BadValue("alarms")) },
            sounds.map { sound(it as? JsonObject ?: throw DecodeException.BadValue("sounds")) },
        )
    }

    private fun alarm(o: JsonObject): MellowAlarm {
        val days = (o["repeatDays"] as? JsonArray ?: throw DecodeException.Missing("repeatDays"))
            .map { Weekday.fromCode(str(it, "repeatDays")) ?: throw DecodeException.BadValue("repeatDays") }
        val reason = optStr(o, "blockedReason")?.let { BlockedReason.fromCode(it) ?: throw DecodeException.BadValue("blockedReason") }
        val state = when (str(o, "state") to reason) {
            "armed" to null -> AlarmState.Armed
            "userOff" to null -> AlarmState.UserOff
            else -> if (str(o, "state") == "blocked" && reason != null) AlarmState.Blocked(reason)
            else throw DecodeException.BadValue("state")
        }
        val a = MellowAlarm(
            id = uuid(o, "id"),
            hour = int(o, "hour"),
            minute = int(o, "minute"),
            repeatDays = days.toSortedSet().toList(),
            label = optStr(o, "label"),
            soundId = str(o, "soundId"),
            state = state,
            blockedSoundName = optStr(o, "blockedSoundName"),
            nextFireAt = optStr(o, "nextFireAt")?.let { date(it, "nextFireAt") },
            createdAt = date(str(o, "createdAt"), "createdAt"),
            updatedAt = date(str(o, "updatedAt"), "updatedAt"),
        )
        if (!a.isValid) throw DecodeException.BadValue("alarm ${a.id}")
        return a
    }

    private fun sound(o: JsonObject) = ImportedSound(
        uuid(o, "id"), str(o, "displayName"), str(o, "fileName"), int(o, "durationMs"),
        date(str(o, "createdAt"), "createdAt"),
    )

    private fun str(o: JsonObject, k: String): String = str(o[k] ?: throw DecodeException.Missing(k), k)

    private fun str(e: kotlinx.serialization.json.JsonElement, k: String): String {
        val p = e as? JsonPrimitive
        if (p == null || !p.isString) throw DecodeException.BadValue(k)
        return p.content
    }

    private fun optStr(o: JsonObject, k: String): String? {
        val e = o[k] ?: throw DecodeException.Missing(k)
        return if (e is JsonNull) null else str(e, k)
    }

    private fun int(o: JsonObject, k: String): Int {
        val p = o[k] as? JsonPrimitive ?: throw DecodeException.Missing(k)
        if (p.isString) throw DecodeException.BadValue(k)
        return p.intOrNull ?: throw DecodeException.BadValue(k)
    }

    private fun uuid(o: JsonObject, k: String): UUID =
        runCatching { UUID.fromString(str(o, k)) }.getOrElse { throw DecodeException.BadValue(k) }

    private fun date(s: String, k: String) = Timestamps.parse(s) ?: throw DecodeException.BadValue(k)
}
