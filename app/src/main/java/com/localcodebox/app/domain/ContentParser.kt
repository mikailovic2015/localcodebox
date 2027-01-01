package com.localcodebox.app.domain

import org.json.JSONObject
import java.net.URI
import java.util.Base64

data class ParsedContent(val type: String, val title: String, val display: String, val host: String? = null)
object ContentParser {
    fun parse(raw: String): ParsedContent {
        val text = raw.trim()
        return when {
            text.startsWith("WIFI:", true) -> {
                val fields = text.substringAfter(':').split(';').filter { it.contains(':') }.associate { it.substringBefore(':') to unescape(it.substringAfter(':')) }
                ParsedContent("wifi", fields["S"] ?: "Wi-Fi", "SSID: ${fields["S"].orEmpty()}\nЗащита: ${fields["T"].orEmpty()}\nПароль: ${fields["P"].orEmpty()}")
            }
            text.startsWith("BEGIN:VCARD", true) || text.startsWith("MECARD:", true) -> ParsedContent("contact", "Контакт", text)
            text.startsWith("geo:", true) -> ParsedContent("geo", "Координаты", text)
            text.startsWith("mailto:", true) -> ParsedContent("mailto", "Электронная почта", text)
            text.startsWith("tel:", true) -> ParsedContent("tel", "Телефон", text)
            text.startsWith("SMSTO:", true) -> ParsedContent("sms", "Сообщение", text)
            text.startsWith("http://", true) || text.startsWith("https://", true) -> runCatching { URI(text) }.getOrNull()?.let { ParsedContent("url", "Ссылка", text, it.host) } ?: ParsedContent("text", "Текст", text)
            text.startsWith('{') || text.startsWith('[') -> runCatching { val j = if (text.startsWith('{')) JSONObject(text).toString(2) else org.json.JSONArray(text).toString(2); ParsedContent("json", "JSON", j) }.getOrElse { ParsedContent("text", "Текст", text) }
            text.matches(Regex("[A-Za-z0-9+/]{16,}={0,2}")) -> runCatching { val decoded = String(Base64.getDecoder().decode(text)); ParsedContent("base64", "Base64", decoded) }.getOrElse { ParsedContent("text", "Текст", text) }
            else -> ParsedContent("text", "Текст", text)
        }
    }
    private fun unescape(s: String) = s.replace("\\;", ";").replace("\\,", ",").replace("\\\\", "\\")
}
