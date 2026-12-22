package com.vardheon.renewwise

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Saves vehicles on the device. Nothing leaves the phone. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("renewwise", Context.MODE_PRIVATE)

    /**
     * Never throws: a damaged entry is skipped, and if the whole text is unreadable the raw text is kept
     * under another key (so nothing is lost for good) and an empty list is returned instead of crashing the app.
     */
    fun loadVehicles(): List<Vehicle> {
        val raw = prefs.getString(KEY_VEHICLES, "[]") ?: "[]"
        return try {
            decode(raw)
        } catch (e: Exception) {
            if (!prefs.contains(KEY_CORRUPT)) prefs.edit().putString(KEY_CORRUPT, raw).apply()
            emptyList()
        }
    }

    fun saveVehicles(vehicles: List<Vehicle>) {
        prefs.edit().putString(KEY_VEHICLES, encode(vehicles)).apply()
    }

    /**
     * Saves off the main thread so tapping Save never janks the UI. One thread does all the writes, so they land in order.
     * [done] runs on that thread afterwards.
     */
    fun saveVehiclesAsync(vehicles: List<Vehicle>, done: () -> Unit = {}) {
        writer.execute {
            saveVehicles(vehicles)
            done()
        }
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

    /** Forgets a sent reminder so the next daily check sends it again (used by "Remind tomorrow"). */
    fun forgetNotified(key: String) {
        saveNotified(loadNotified() - key)
    }

    fun loadAppLock(): Boolean = prefs.getBoolean(KEY_LOCK, false)
    fun saveAppLock(on: Boolean) { prefs.edit().putBoolean(KEY_LOCK, on).apply() }

    /** When the daily reminder check last ran, in epoch millis. 0 if it never has. Shown in the reminder health check. */
    fun loadLastCheck(): Long = prefs.getLong(KEY_LAST_CHECK, 0L)
    fun saveLastCheck(millis: Long) { prefs.edit().putLong(KEY_LAST_CHECK, millis).apply() }

    /** Lite mode: 0 = automatic (by the phone's memory), 1 = always on, 2 = always off. */
    fun loadLiteMode(): Int = prefs.getInt(KEY_LITE, 0)
    fun saveLiteMode(mode: Int) { prefs.edit().putInt(KEY_LITE, mode).apply() }

    /** Erases everything the app keeps: vehicles, sent-reminder keys and settings. Attachments are deleted by the caller. */
    fun eraseAll() { prefs.edit().clear().apply() }

    fun onboardingDone(): Boolean = prefs.getBoolean(KEY_ONBOARDED, false)
    fun saveOnboardingDone() { prefs.edit().putBoolean(KEY_ONBOARDED, true).apply() }

    companion object {
        private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "renewwise-store").apply { isDaemon = false } }
        private const val KEY_CORRUPT = "vehicles_unreadable"
        private const val KEY_LAST_CHECK = "last_check"
        private const val KEY_LITE = "lite_mode"
        private const val KEY_LOCK = "app_lock"
        private const val KEY_ONBOARDED = "onboarded"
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
                    .put("type", v.type.name)
                    .also { o -> v.odometerKm?.let { km -> o.put("km", km) } }
                    .put("docs", docs))
            }
            return array
        }

        private fun vehiclesFromJson(array: JSONArray): List<Vehicle> =
            (0 until array.length()).mapNotNull { i ->
                runCatching {
                    val o = array.getJSONObject(i)
                    val docsArray = o.optJSONArray("docs") ?: JSONArray()
                    val docs = (0 until docsArray.length()).mapNotNull { j -> runCatching { docFromJson(docsArray.getJSONObject(j)) }.getOrNull() }
                    val type = runCatching { VehicleType.valueOf(o.optString("type", "CAR")) }.getOrDefault(VehicleType.CAR)
                    Vehicle(o.getString("id"), o.getString("name"), o.optString("reg", ""), docs, type, if (o.has("km")) o.getLong("km") else null)
                }.getOrNull()
            }

        private fun docToJson(d: Doc): JSONObject {
            val history = JSONArray()
            d.history.forEach {
                val r = JSONObject().put("expiry", it.expiry.toString()).put("renewed", it.renewedOn.toString())
                it.cost?.let { c -> r.put("cost", c) }
                history.put(r)
            }
            val files = JSONArray()
            d.attachments.forEach { files.put(it) }
            val o = JSONObject()
                .put("id", d.id)
                .put("type", d.type.name)
                .put("expiry", d.expiry.toString())
                .put("number", d.number)
                .put("history", history)
                .put("files", files)
            d.remindDays?.let { days -> o.put("remind", JSONArray().also { a -> days.forEach { a.put(it) } }) }
            d.dueKm?.let { o.put("dueKm", it) }
            return o
        }

        private fun docFromJson(d: JSONObject): Doc {
            val h = d.optJSONArray("history") ?: JSONArray()
            val history = (0 until h.length()).map { i ->
                val r = h.getJSONObject(i)
                Renewal(
                    LocalDate.parse(r.getString("expiry")),
                    LocalDate.parse(r.getString("renewed")),
                    if (r.has("cost")) r.getLong("cost") else null,
                )
            }
            val f = d.optJSONArray("files") ?: JSONArray()
            val attachments = (0 until f.length()).map { i -> f.getString(i) }
            val r = d.optJSONArray("remind")
            val remind = r?.let { a -> (0 until a.length()).map { i -> a.getLong(i) } }
            return Doc(
                id = d.getString("id"),
                type = runCatching { DocType.valueOf(d.getString("type")) }.getOrDefault(DocType.OTHER),
                expiry = LocalDate.parse(d.getString("expiry")),
                number = d.optString("number", ""),
                history = history,
                attachments = attachments,
                remindDays = remind,
                dueKm = if (d.has("dueKm")) d.getLong("dueKm") else null,
            )
        }
    }
}
