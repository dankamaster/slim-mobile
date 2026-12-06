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
        val clean = v.replace(Regex("[ ()-]"), "")
        val number = if (clean.matches(Regex("8[0-9]{10}"))) "+7" + clean.drop(1) else if (clean.matches(Regex("7[0-9]{10}"))) "+" + clean else clean
        return if (number.matches(Regex("\\+[1-9][0-9]{7,14}"))) number else ""
    }
    fun validEvent(channel: String, stage: String, at: Long, evidence: String, duration: Long?): Boolean {
        if (channel !in channels || stage !in stages || at <= 0 || at >= 4102444800000L) return false
        return when(stage) {
            "notification" -> channel != "phone" && evidence == "notification" && duration == null
            "call_in", "call_out", "call_missed" -> channel == "phone" && evidence == "call_log" && duration != null && duration in 0L..86400L
            else -> evidence == "manual" && duration == null
        }
    }
    fun matchTitle(registered: String, actual: String?): Boolean = actual != null && registered.isNotBlank() && registered == actual.trim()
}
