package org.slim.mobile

object Rules {
    val channels = setOf("telegram", "max", "phone")
    val stages = setOf("notification", "call_in", "call_out", "call_missed", "interview_scheduled", "interview_completed", "second_stage", "offer", "hired", "rejected")
    fun channel(pkg: String): String? = when(pkg) {
        "org.telegram.messenger", "org.telegram.messenger.web" -> "telegram"
        "ru.oneme.app" -> "max"
        else -> null
    }
    fun caseId(s: String) = s.matches(Regex("[A-Za-z0-9_-]{1,64}"))
    fun normalize(channel: String, value: String): String {
        val v = value.trim()
        if (channel != "phone") return v
        val number = v.replace(Regex("[ ()-]"), "")
        return if (number.matches(Regex("\\+[1-9][0-9]{7,14}"))) number else ""
    }
    fun matchTitle(registered: String, actual: String?): Boolean = actual != null && registered.isNotBlank() && registered == actual.trim()
}
