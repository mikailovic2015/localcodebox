package com.localcodebox.app.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.boxStore by preferencesDataStore("localcodebox")
class Preferences(private val context: Context) {
    private val auto = booleanPreferencesKey("server_autostart")
    private val port = intPreferencesKey("base_port")
    private val root = stringPreferencesKey("root_directory")
    private val oneFile = stringPreferencesKey("shared_file")
    private val theme = stringPreferencesKey("theme")
    private val presets = stringSetPreferencesKey("generator_presets")
    val settings = context.boxStore.data.map { mapOf("autostart" to (it[auto] ?: false), "port" to (it[port] ?: 8080), "root" to (it[root] ?: "/sdcard"), "oneFile" to (it[oneFile] ?: ""), "theme" to (it[theme] ?: "system"), "presets" to (it[presets] ?: emptySet<String>())) }
    suspend fun setAutostart(value: Boolean) { context.boxStore.edit { it[auto] = value } }
    suspend fun setPort(value: Int) { context.boxStore.edit { it[port] = value.coerceIn(1024, 65535) } }
    suspend fun setRoot(value: String) { context.boxStore.edit { it[root] = value } }
    suspend fun setOneFile(value: String) { context.boxStore.edit { it[oneFile] = value } }
    suspend fun setTheme(value: String) { context.boxStore.edit { it[theme] = value } }
    suspend fun addPreset(value: String) { context.boxStore.edit { val current = it[presets] ?: emptySet(); it[presets] = current + value } }
}
