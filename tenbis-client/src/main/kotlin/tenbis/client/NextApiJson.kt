package tenbis.client

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** Reading a NextApi answer (`{"Success":…, "Errors":[{"ErrorDesc":…}], "Data":…}`) as a JSON tree. */
internal object NextApiJson {
    fun success(obj: JsonObject): Boolean = (obj["Success"] as? JsonPrimitive)?.booleanOrNull == true

    /** 10bis's own message for the first error, in Hebrew. */
    fun firstError(obj: JsonObject): String? = ((obj["Errors"] as? JsonArray)?.firstOrNull() as? JsonObject)?.text("ErrorDesc")

    /** A string field; null when missing or JSON null. */
    fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}
