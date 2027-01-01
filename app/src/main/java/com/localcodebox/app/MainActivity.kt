package com.localcodebox.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import androidx.room.Room
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import com.localcodebox.app.data.*
import com.localcodebox.app.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme { LocalCodeBoxApp(intent?.getStringExtra("shared_image")) } } }
}
class BoxViewModel(private val dao: HistoryDao) : ViewModel() {
    private val mutable = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)
    val result = mutable.asStateFlow()
    val records = dao.all().stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), emptyList())
    fun delete(id: Long) { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { dao.deleteById(id) } }
    fun favorite(id: Long) { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { dao.toggleFavorite(id) } }
    fun clear() { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { dao.clearAll() } }
    fun found(text: String, format: String) { if (mutable.value?.first != text) { mutable.value = text to format; viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { val latest = dao.all().first().firstOrNull(); if (latest?.rawPayload != text) dao.insert(ScanRecord(timestamp = System.currentTimeMillis(), format = format, content = text, type = com.localcodebox.app.domain.ContentParser.parse(text).type, rawPayload = text)) } } }
    companion object { fun factory(dao: HistoryDao) = object : ViewModelProvider.Factory { @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T = BoxViewModel(dao) as T } }
}
@Composable private fun LocalCodeBoxApp(shared: String?) {
    val context = LocalContext.current
    val db = remember { Room.databaseBuilder(context, LocalDatabase::class.java, "localcodebox.db").build() }
    val vm: BoxViewModel = viewModel(factory = BoxViewModel.factory(db.historyDao()))
    val nav = rememberNavController()
    LaunchedEffect(Unit) {
        val prefs = Preferences(context)
        val settings = prefs.settings.first()
        val allowed = Build.VERSION.SDK_INT < 30 || android.os.Environment.isExternalStorageManager()
        if (settings["autostart"] == true && allowed) {
            val intent = Intent(context, com.localcodebox.app.service.LocalServerService::class.java)
                .putExtra(com.localcodebox.app.service.LocalServerService.ROOT, settings["root"] as? String ?: "/sdcard")
                .putExtra(com.localcodebox.app.service.LocalServerService.PORT, settings["port"] as? Int ?: 8080)
            runCatching { if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent) }
        }
    }
    var selected by remember { mutableIntStateOf(0) }
    val tabs = listOf("Сканер", "Генератор", "Сервер")
    LaunchedEffect(shared) { if (!shared.isNullOrBlank()) { runCatching { val uri = Uri.parse(shared); context.contentResolver.openInputStream(uri)?.use { stream -> val bitmap = android.graphics.BitmapFactory.decodeStream(stream); val pixels = IntArray(bitmap.width * bitmap.height); bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height); val source = com.google.zxing.RGBLuminanceSource(bitmap.width, bitmap.height, pixels); val res = com.google.zxing.MultiFormatReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))); vm.found(res.text, res.barcodeFormat.name) } } } }
    Scaffold(bottomBar = { NavigationBar { tabs.forEachIndexed { i, title -> NavigationBarItem(selected == i, { selected = i; nav.navigate(listOf("scan", "make", "server")[i]) { launchSingleTop = true } }, icon = { Text(listOf("⌗", "▦", "◉")[i]) }, label = { Text(title) }) } } }) { padding ->
        NavHost(nav, startDestination = "scan", modifier = Modifier.padding(padding)) {
            composable("scan") { ScannerScreen(vm) }
            composable("make") { GeneratorScreen() }
            composable("server") { ServerScreen() }
        }
    }
}
