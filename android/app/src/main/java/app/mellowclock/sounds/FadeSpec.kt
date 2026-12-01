package app.mellowclock.sounds

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.pow

/** The fade numbers Android needs from `fade_spec_v1.json` (design file 49). */
data class FadeSpec(val version: Int, val rampSeconds: Double, val floorDb: Double) {
    /** `gain_dB(t) = F × (1 − t/T)` for 0 ≤ t ≤ T, then 0 dB. */
    fun gainDb(seconds: Double): Double = when {
        seconds <= 0 -> floorDb
        seconds >= rampSeconds -> 0.0
        else -> floorDb * (1 - seconds / rampSeconds)
    }

    fun amplitude(seconds: Double): Double = 10.0.pow(gainDb(seconds) / 20)

    companion object {
        fun parse(json: String): FadeSpec {
            val o = Json.parseToJsonElement(json) as JsonObject
            require(o.getValue("curve").jsonPrimitive.content == "linear-db") { "unknown fade curve" }
            return FadeSpec(
                o.getValue("version").jsonPrimitive.content.toInt(),
                o.getValue("rampSeconds").jsonPrimitive.double,
                o.getValue("floorDb").jsonPrimitive.double,
            )
        }
    }
}
