package com.vardheon.renewwise

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Saves vehicles on the device. Nothing leaves the phone. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("renewwise", Context.MODE_PRIVATE)

    fun loadVehicles(): List<Vehicle> = decode(prefs.getString(KEY_VEHICLES, "[]") ?: "[]")

    fun saveVehicles(vehicles: List<Vehicle>) {
        prefs.edit().putString(KEY_VEHICLES, encode(vehicles)).apply()
    }

    /** Reminder keys already sent (see [Doc.reminderKey]), so the same reminder is never repeated. */
    fun loadNotified(): Set<String> = prefs.getStringSet(KEY_NOTIFIED, emptySet())?.toSet() ?: emptySet()

    fun saveNotified(keys: Set<String>) {
        prefs.edit().putStringSet(KEY_NOTIFIED, keys.toSet()).apply()
    }

    /** Hour (0-23) when the daily reminder goes out. */
    fun loadReminderHour(): Int = prefs.getInt(KEY_HOUR, REMINDER_HOUR).coerceIn(0, 23)

    fun saveReminderHour(hour: Int) {
        prefs.edit().putInt(KEY_HOUR, hour.coerceIn(0, 23)).apply()
    }

    companion object {
        private const val KEY_HOUR = "reminder_hour"
        private const val KEY_VEHICLES = "vehicles"
        private const val KEY_NOTIFIED = "notified"
        private const val BACKUP_APP = "RenewWise"
        private const val BACKUP_FORMAT = 2

        fun encode(vehicles: List<Vehicle>): String = vehiclesToJson(vehicles).toString()

        fun decode(json: String): List<Vehicle> = vehiclesFromJson(JSONArray(json))

        /** A backup file: the vehicles plus a small header so a random JSON file is not mistaken for one. */
        fun encodeBackup(vehicles: List<Vehicle>): String = JSONObject()
            .put("app", BACKUP_APP)
            .put("format", BACKUP_FORMAT)
            .put("vehicles", vehiclesToJson(vehicles))
            .toString(2)

        /** Reads a backup. Also accepts the plain list the app stored before backups existed. Throws if it is not one. */
        fun decodeBackup(text: String): List<Vehicle> {
            val trimmed = text.trim()
            if (trimmed.startsWith("[")) return vehiclesFromJson(JSONArray(trimmed))
            val o = JSONObject(trimmed)
            require(o.optString("app") == BACKUP_APP) { "Not a RenewWise backup" }
            return vehiclesFromJson(o.getJSONArray("vehicles"))
        }

        private fun vehiclesToJson(vehicles: List<Vehicle>): JSONArray {
            val array = JSONArray()
            vehicles.forEach { v ->
                val docs = JSONArray()
                v.docs.forEach { docs.put(docToJson(it)) }
                array.put(JSONObject()
                    .put("id", v.id)
                    .put("name", v.name)
                    .put("reg", v.regNumber)
                    .put("docs", docs))
            }
            return array
        }

        private fun vehiclesFromJson(array: JSONArray): List<Vehicle> =
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                val docsArray = o.getJSONArray("docs")
                val docs = (0 until docsArray.length()).map { j -> docFromJson(docsArray.getJSONObject(j)) }
                Vehicle(o.getString("id"), o.getString("name"), o.optString("reg", ""), docs)
            }

        private fun docToJson(d: Doc): JSONObject {
            val history = JSONArray()
            d.history.forEach {
                history.put(JSONObject().put("expiry", it.expiry.toString()).put("renewed", it.renewedOn.toString()))
            }
            return JSONObject()
                .put("id", d.id)
                .put("type", d.type.name)
                .put("expiry", d.expiry.toString())
                .put("number", d.number)
                .put("history", history)
        }

        private fun docFromJson(d: JSONObject): Doc {
            val h = d.optJSONArray("history") ?: JSONArray()
            val history = (0 until h.length()).map { i ->
                val r = h.getJSONObject(i)
                Renewal(LocalDate.parse(r.getString("expiry")), LocalDate.parse(r.getString("renewed")))
            }
            return Doc(
                id = d.getString("id"),
                type = DocType.valueOf(d.getString("type")),
                expiry = LocalDate.parse(d.getString("expiry")),
                number = d.optString("number", ""),
                history = history,
            )
        }
    }
}
