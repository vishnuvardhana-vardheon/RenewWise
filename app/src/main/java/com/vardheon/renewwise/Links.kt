package com.vardheon.renewwise

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Where a document type can be renewed. Opened in the user's own browser or maps app; the app itself never goes online. */
data class RenewLink(val label: String, val intent: Intent)

fun renewLink(vehicle: Vehicle, doc: Doc): RenewLink? = when (doc.type) {
    DocType.INSURANCE -> RenewLink(
        "Renew insurance online",
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode("renew ${vehicle.type.searchName} insurance online India"))),
    )
    DocType.PUC -> RenewLink("Find a PUC centre nearby", Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("PUC centre"))))
    DocType.ROAD_TAX, DocType.FITNESS, DocType.PERMIT -> RenewLink(
        "Open Parivahan",
        Intent(Intent.ACTION_VIEW, Uri.parse("https://vahan.parivahan.gov.in/")),
    )
    DocType.SERVICE -> RenewLink("Find a service centre nearby", Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("${vehicle.type.searchName} service centre"))))
    DocType.TYRES -> RenewLink("Find a tyre shop nearby", Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("tyre shop"))))
    DocType.BATTERY -> RenewLink("Find a battery shop nearby", Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("battery shop"))))
    DocType.OTHER -> null
}

val VehicleType.searchName: String get() = when (this) {
    VehicleType.BIKE -> "bike"
    VehicleType.CAR -> "car"
    VehicleType.COMMERCIAL -> "commercial vehicle"
}

fun openLink(context: Context, link: RenewLink): Boolean = try {
    context.startActivity(link.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (e: Exception) { false }
