package com.localcodebox.app.server

import android.content.Context
import android.webkit.MimeTypeMap
import com.localcodebox.app.domain.SafeFiles
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicLong

class FileServer(private val context: Context, private val root: File, host: String, port: Int) : NanoHTTPD(host, port) {
    val requests = AtomicLong(0)
    override fun serve(session: IHTTPSession): Response {
        requests.incrementAndGet()
        val method = session.method
        val path = session.uri
        return try {
            when {
                path == "/" -> asset("index.html", "text/html; charset=utf-8", method)
                path == "/styles.css" -> asset("styles.css", "text/css; charset=utf-8", method)
                path == "/app.js" -> asset("app.js", "application/javascript; charset=utf-8", method)
                path == "/api/info" -> json(JSONObject().put("ip", LocalAddress.current() ?: "").put("port", listeningPort).put("requests", requests.get()).put("root", "/"))
                path == "/api/list" -> listing(session.parameters["path"]?.firstOrNull().orEmpty())
                path.startsWith("/files/") || path.startsWith("/download/") -> file(path.substringAfter('/').substringAfter('/'), path.startsWith("/download/"), session.headers["range"], method)
                else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain; charset=utf-8", "Not found")
            }
        } catch (_: SecurityException) { newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain; charset=utf-8", "Access denied") }
        catch (_: Exception) { newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain; charset=utf-8", "Request failed") }
    }
    private fun asset(name: String, mime: String, method: Method): Response {
        if (method != Method.GET && method != Method.HEAD) return status(Response.Status.METHOD_NOT_ALLOWED)
        val bytes = context.assets.open(name).use { it.readBytes() }
        return newFixedLengthResponse(Response.Status.OK, mime, if (method == Method.HEAD) "" else String(bytes, StandardCharsets.UTF_8)).also { it.addHeader("Cache-Control", "no-store") }
    }
    private fun json(value: JSONObject) = newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", value.toString())
    private fun listing(path: String): Response {
        val dir = SafeFiles.resolve(root, path) ?: return status(Response.Status.FORBIDDEN)
        if (!dir.isDirectory || !dir.canRead()) return status(Response.Status.NOT_FOUND)
        val arr = JSONArray()
        dir.listFiles()?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })?.forEach { f ->
            if (SafeFiles.isWithin(root, f)) {
                val ext = f.extension.lowercase(); val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
                arr.put(JSONObject().put("name", f.name).put("path", (path.trim('/') + "/" + f.name).trim('/')).put("directory", f.isDirectory).put("size", f.length()).put("modified", f.lastModified()).put("type", mime))
            }
        }
        return json(JSONObject().put("path", path).put("items", arr))
    }
    private fun file(relative: String, download: Boolean, rangeHeader: String?, method: Method): Response {
        if (method != Method.GET && method != Method.HEAD) return status(Response.Status.METHOD_NOT_ALLOWED)
        val f = SafeFiles.resolve(root, relative) ?: return status(Response.Status.FORBIDDEN)
        if (!f.isFile || !f.canRead()) return status(Response.Status.NOT_FOUND)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream"
        val range = try { SafeFiles.parseRange(rangeHeader, f.length()) } catch (_: IllegalArgumentException) { return newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE, "text/plain", "Range not satisfiable").also { it.addHeader("Content-Range", "bytes */${f.length()}") } }
        val start = range?.start ?: 0L; val length = range?.length ?: f.length()
        val input: InputStream = if (method == Method.HEAD) ByteArrayInputStream(ByteArray(0)) else FileInputStream(f).also { it.skip(start) }
        val response = newFixedLengthResponse(if (range == null) Response.Status.OK else Response.Status.PARTIAL_CONTENT, mime, input, if (method == Method.HEAD) 0 else length)
        response.addHeader("Accept-Ranges", "bytes")
        if (method == Method.HEAD) response.addHeader("Content-Length", length.toString())
        if (range != null) response.addHeader("Content-Range", "bytes ${range.start}-${range.end}/${f.length()}")
        val encoded = URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")
        val fallback = f.name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
        response.addHeader("Content-Disposition", "${if (download) "attachment" else "inline"}; filename=\"$fallback\"; filename*=UTF-8''$encoded")
        return response
    }
    private fun status(s: Response.Status) = newFixedLengthResponse(s, "text/plain; charset=utf-8", "")
}
