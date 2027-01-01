package com.localcodebox.app.domain

object Payloads {
    fun wifi(ssid: String, password: String, security: String): String = "WIFI:T:${escape(security)};S:${escape(ssid)};P:${escape(password)};;"
    fun vcard(name: String, phone: String, email: String) = "BEGIN:VCARD\nVERSION:3.0\nFN:$name\nTEL:$phone\nEMAIL:$email\nEND:VCARD"
    private fun escape(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")
}
