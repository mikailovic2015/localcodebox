package com.localcodebox.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.zxing.*
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.localcodebox.app.BoxViewModel
import com.localcodebox.app.domain.ContentParser
import com.localcodebox.app.domain.Payloads
import com.localcodebox.app.generator.CodeGenerator
import com.localcodebox.app.service.LocalServerService
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable fun ScannerScreen(vm: BoxViewModel) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    var message by remember { mutableStateOf("") }
    var historyQuery by remember { mutableStateOf("") }
    var formatFilter by remember { mutableStateOf("") }
    var enhanceContrast by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val cameraRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        if (!allowed) message = "Разрешение на камеру не предоставлено."
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bitmap = android.graphics.BitmapFactory.decodeStream(stream) ?: error("Не удалось открыть изображение")
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val decoded = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels))))
                vm.found(decoded.text, decoded.barcodeFormat.name)
            } ?: error("Не удалось прочитать изображение")
        }.onFailure { message = "Код не найден: ${it.localizedMessage ?: "ошибка изображения"}" }
    }
    val result by vm.result.collectAsState()
    val records by vm.records.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Сканер", style = MaterialTheme.typography.headlineMedium)
        if (granted) {
            ScannerCamera(Modifier.fillMaxWidth().height(300.dp), { text, format -> vm.found(text, format) }, { enhanceContrast }, { camera = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = camera?.cameraInfo?.hasFlashUnit() == true, onClick = { torch = !torch; camera?.cameraControl?.enableTorch(torch) }) { Text(if (torch) "Выключить фонарик" else "Фонарик") }
                FilterChip(enhanceContrast, { enhanceContrast = !enhanceContrast }, label = { Text("Контраст / инверсия") })
            }
            Text("Зум: ${"%.1f".format(zoom)}×")
            Slider(value = zoom, onValueChange = { zoom = it; camera?.cameraControl?.setZoomRatio(it) }, valueRange = 1f..(camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 4f).coerceAtLeast(1f))
        } else {
            Text("Для сканирования нужен доступ к камере. Можно выбрать изображение из галереи.")
            Button(onClick = { cameraRequest.launch(Manifest.permission.CAMERA) }) { Text("Разрешить камеру") }
        }
        OutlinedButton(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text("Импортировать изображение") }
        if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
        result?.let { (raw, format) ->
            val parsed = ContentParser.parse(raw)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(parsed.title, style = MaterialTheme.typography.titleLarge)
                    parsed.host?.let { Text("Хост: $it") }
                    Text(parsed.display)
                    Text("Формат: $format")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("LocalCodeBox", raw))
                        }) { Text("Копировать") }
                        if (parsed.type == "url") OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(raw))) } }) { Text("Открыть") }
                    }
                    OutlinedButton(onClick = { records.firstOrNull { it.rawPayload == raw }?.let { vm.favorite(it.id) } }) { Text("☆ Избранное") }
                }
            }
        }
        if (records.isNotEmpty()) {
            OutlinedTextField(historyQuery, { historyQuery = it }, label = { Text("Поиск истории") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("", "QR_CODE", "EAN_13", "CODE_128").forEach { format ->
                    FilterChip(formatFilter == format, { formatFilter = format }, label = { Text(format.ifEmpty { "Все форматы" }) })
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("История", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { vm.clear() }) { Text("Очистить") }
            }
            records.filter { (formatFilter.isEmpty() || it.format == formatFilter) && it.content.contains(historyQuery, ignoreCase = true) }.take(20).forEach { record ->
                Card(onClick = { vm.found(record.rawPayload, record.format) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(record.content.take(100))
                            Text("${record.format} · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(record.timestamp))}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { vm.favorite(record.id) }) { Text(if (record.isFavorite) "★" else "☆") }
                        TextButton(onClick = { vm.delete(record.id) }) { Text("Удалить") }
                    }
                }
            }
        }
    }
}

@Composable fun GeneratorScreen() {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }; var kind by remember { mutableStateOf("QR_CODE") }; var error by remember { mutableStateOf("M") }; var margin by remember { mutableIntStateOf(2) }; var ink by remember { mutableIntStateOf(android.graphics.Color.BLACK) }; var paper by remember { mutableIntStateOf(android.graphics.Color.WHITE) }; var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }; var message by remember { mutableStateOf("") }; var exported by remember { mutableStateOf<Uri?>(null) }
    val scope = rememberCoroutineScope()
    val writeRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> if (allowed) bitmap?.let { image -> scope.launch { val saved = withContext(Dispatchers.IO) { savePng(context, image) }; message = saved.first; exported = saved.second } } else message = "Для сохранения PNG нужно разрешение на запись." }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Генератор", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(input, { input = it }, label = { Text("Текст или payload") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("QR_CODE", "DATA_MATRIX", "CODE_128", "EAN_13", "EAN_8", "UPC_A", "CODE_39", "ITF").forEach { item -> FilterChip(kind == item, { kind = item }, label = { Text(item) }) } }
        if (kind == "QR_CODE") { Row { listOf("L", "M", "Q", "H").forEach { FilterChip(error == it, { error = it }, label = { Text(it) }) } } }
        Text("Отступ: $margin"); Slider(value = margin.toFloat(), onValueChange = { margin = it.toInt() }, valueRange = 0f..16f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick = { ink = if (ink == android.graphics.Color.BLACK) android.graphics.Color.rgb(25, 70, 140) else android.graphics.Color.BLACK }) { Text("Цвет кода") }; OutlinedButton(onClick = { paper = if (paper == android.graphics.Color.WHITE) android.graphics.Color.rgb(255, 248, 230) else android.graphics.Color.WHITE }) { Text("Цвет фона") } }
        Text("Поле payload Wi-Fi"); var ssid by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }; Button(onClick = { input = Payloads.wifi(ssid, pass, if (pass.isBlank()) "nopass" else "WPA") }) { Text("Собрать Wi-Fi payload") }
        OutlinedTextField(ssid, { ssid = it }, label = { Text("SSID") }); OutlinedTextField(pass, { pass = it }, label = { Text("Пароль") })
        Button(onClick = { runCatching { val format = BarcodeFormat.valueOf(kind); val matrix = CodeGenerator.encode(input, format, if (kind.startsWith("EAN") || kind == "UPC_A" || kind == "ITF" || kind == "CODE_128" || kind == "CODE_39") 900 else 640, if (kind.startsWith("EAN") || kind == "UPC_A" || kind == "ITF" || kind == "CODE_128" || kind == "CODE_39") 240 else 640, margin, error); bitmap = matrixBitmap(matrix, ink, paper) }.onFailure { message = it.localizedMessage ?: "Не удалось создать код" } }, modifier = Modifier.fillMaxWidth()) { Text("Создать код") }
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 320.dp)) }
        if (bitmap != null) Button(onClick = { val image = bitmap!!; if (Build.VERSION.SDK_INT <= 28 && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) writeRequest.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else scope.launch { val saved = withContext(Dispatchers.IO) { savePng(context, image) }; message = saved.first; exported = saved.second } }) { Text("Сохранить PNG") }
        if (exported != null) OutlinedButton(onClick = { runCatching { val share = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, exported).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); share.clipData = android.content.ClipData.newUri(context.contentResolver, "LocalCodeBox PNG", exported); context.startActivity(Intent.createChooser(share, "Отправить PNG")) }.onFailure { message = "Не удалось открыть отправку: ${it.localizedMessage}" } }) { Text("Отправить") }
        if (message.isNotEmpty()) Text(message)
    }
}
private fun matrixBitmap(matrix: BitMatrix, foreground: Int, background: Int): android.graphics.Bitmap { val b = android.graphics.Bitmap.createBitmap(matrix.width, matrix.height, android.graphics.Bitmap.Config.ARGB_8888); for (y in 0 until matrix.height) for (x in 0 until matrix.width) b.setPixel(x, y, if (matrix[x, y]) foreground else background); return b }
private fun savePng(context: android.content.Context, bitmap: android.graphics.Bitmap): Pair<String, Uri?> = runCatching {
    val name = "LocalCodeBox-${System.currentTimeMillis()}.png"
    val uri = if (Build.VERSION.SDK_INT >= 29) {
        val values = android.content.ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/png"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LocalCodeBox"); put(MediaStore.Images.Media.IS_PENDING, 1) }
        val mediaUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Хранилище не создало файл")
        context.contentResolver.openOutputStream(mediaUri)?.use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) } ?: error("Не удалось записать PNG")
        values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0); context.contentResolver.update(mediaUri, values, null, null)
        mediaUri
    } else {
        val dir = java.io.File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "LocalCodeBox")
        check(dir.exists() || dir.mkdirs()) { "Не удалось создать Pictures/LocalCodeBox" }
        val file = java.io.File(dir, name)
        file.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
        android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
        androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
    "PNG сохранён в Pictures/LocalCodeBox" to uri
}.getOrElse { "Ошибка сохранения: ${it.localizedMessage}" to null }

@Composable fun ServerScreen() {
    val context = LocalContext.current
    var running by remember { mutableStateOf(false) }; var path by remember { mutableStateOf("/sdcard") }; var port by remember { mutableStateOf("8080") }; var message by remember { mutableStateOf("") }; var autoStart by remember { mutableStateOf(false) }; var browsing by remember { mutableStateOf(false) }
    val preferences = remember { com.localcodebox.app.data.Preferences(context) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(preferences) { preferences.settings.collect { prefs -> path = prefs["root"] as? String ?: path; port = (prefs["port"] as? Int ?: 8080).toString(); autoStart = prefs["autostart"] as? Boolean ?: false } }
    val allFilesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()) message = "Доступ к файлам разрешён" else message = "Для общего доступа к файлам требуется разрешение" }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Локальный сервер", style = MaterialTheme.typography.headlineMedium)
        Text("Файлы доступны только устройствам в вашей локальной сети. Сервер не обращается к внешним службам.")
        OutlinedTextField(path, { path = it }, label = { Text("Корневая папка") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { browsing = !browsing }) { Text(if (browsing) "Скрыть папки" else "Выбрать папку") }
        if (browsing) {
            val directory = java.io.File(path)
            Text("Папка: ${directory.absolutePath}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { path = directory.parentFile?.absolutePath ?: path }) { Text("Вверх") }
                Button(onClick = { browsing = false; scope.launch { preferences.setRoot(path) } }) { Text("Выбрать эту папку") }
            }
            (directory.listFiles()?.filter { it.isDirectory && it.canRead() }?.sortedBy { it.name.lowercase() } ?: emptyList()).take(80).forEach { child -> TextButton(onClick = { path = child.absolutePath }) { Text("📁 ${child.name}") } }
        }
        OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Базовый порт") })
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(autoStart, { value -> autoStart = value; scope.launch { preferences.setAutostart(value) } }); Text("Автозапуск сервера") }
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) Button(onClick = { runCatching { allFilesLauncher.launch(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))) }.onFailure { allFilesLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }) { Text("Разрешить доступ к файлам") }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) Button(onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Разрешить уведомления") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { val intent = Intent(context, LocalServerService::class.java).putExtra(LocalServerService.ROOT, path).putExtra(LocalServerService.PORT, port.toIntOrNull() ?: 8080); scope.launch { preferences.setRoot(path); preferences.setPort(port.toIntOrNull() ?: 8080) }; runCatching { if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent); running = true; message = "Запуск запрошен" }.onFailure { message = "Не удалось запустить сервер: ${it.localizedMessage}" } }) { Text("Запустить сервер") }
            OutlinedButton(onClick = { context.stopService(Intent(context, LocalServerService::class.java)); running = false; message = "Сервер остановлен" }) { Text("Остановить") }
        }
        if (message.isNotEmpty()) Text(message)
        val address = remember { com.localcodebox.app.server.LocalAddress.current() }
        val actualUrl = address?.let { "http://$it:${port.toIntOrNull() ?: 8080}/" }
        if (actualUrl != null) {
            val qr = remember(actualUrl) { runCatching { matrixBitmap(MultiFormatWriter().encode(actualUrl, BarcodeFormat.QR_CODE, 420, 420, mapOf(EncodeHintType.MARGIN to 2)), android.graphics.Color.BLACK, android.graphics.Color.WHITE) }.getOrNull() }
            qr?.let { Image(it.asImageBitmap(), "Ссылка на сервер", Modifier.fillMaxWidth().height(280.dp)) }
            Text(actualUrl, style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("LocalCodeBox", actualUrl)) }) { Text("Копировать ссылку") }
        } else Text("LAN IPv4 не найден. Подключите устройство к Wi-Fi или Ethernet.")
        Text("IP определяется по активным LAN интерфейсам. Если адрес не найден, подключите устройство к Wi-Fi или Ethernet.")
    }
}
