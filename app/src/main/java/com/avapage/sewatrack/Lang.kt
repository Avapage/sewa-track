package com.avapage.sewatrack

/** App language: "id" Indonesian, "en" English. User chooses. */
object Lang {
    var current: String = "id"
    val en: Boolean get() = current == "en"

    fun t(id: String, enText: String): String = if (en) enText else id
}
