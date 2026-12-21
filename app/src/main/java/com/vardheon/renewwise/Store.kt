package com.vardheon.renewwise

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Saves vehicles and the Pro flag on the device. Nothing leaves the phone. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("renewwise", Context.MODE_PRIVATE)

    fun loadVehicles(): List<Vehicle> = decode(prefs.getString(KEY_VEHICLES, "[]") ?: "[]")

    fun saveVehicles(vehicles: List<Vehicle>) {
        prefs.edit().putString(KEY_VEHICLES, encode(vehicles)).apply()
    }

    var isPro: Boolean
        get() = prefs.getBoolean(KEY_PRO, false)
        set(value) { prefs.edit().putBoolean(KEY_PRO, value).apply() }

    companion object {
        private const val KEY_VEHICLES = "vehicles"
        private const val KEY_PRO = "pro"

        fun encode(vehicles: List<Vehicle>): String {
            val array = JSONArray()
            vehicles.forEach { v ->
                val docs = JSONArray()
                v.docs.forEach { d ->
                    docs.put(JSONObject()
                        .put("id", d.id)
                        .put("type", d.type.name)
                        .put("expiry", d.expiry.toString()))
                }
                array.put(JSONObject()
                    .put("id", v.id)
                    .put("name", v.name)
                    .put("reg", v.regNumber)
                    .put("docs", docs))
            }
            return array.toString()
        }

        fun decode(json: String): List<Vehicle> {
            val array = JSONArray(json)
            return (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                val docsArray = o.getJSONArray("docs")
                val docs = (0 until docsArray.length()).map { j ->
                    val d = docsArray.getJSONObject(j)
                    Doc(
                        id = d.getString("id"),
                        type = DocType.valueOf(d.getString("type")),
                        expiry = LocalDate.parse(d.getString("expiry")),
                    )
                }
                Vehicle(o.getString("id"), o.getString("name"), o.getString("reg"), docs)
            }
        }
    }
}
