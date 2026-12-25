// 二次开发新增：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.ui.exams

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.xingheyuzhuan.shiguangschedule.data.repository.parseCsvRows
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

@Composable
internal actual fun rememberExamTablePicker(
    onPicked: (fileName: String, rows: List<List<String>>?) -> Unit
): (() -> Unit)? {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            onPicked("", null)
            return@rememberLauncherForActivityResult
        }
        val name = queryDisplayName(context, uri) ?: "考试表格"
        val rows = runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.isEmpty()) null else parseExamTableBytes(bytes)
        }.getOrNull()
        onPicked(name, rows)
    }
    return remember(launcher) {
        {
            launcher.launch(
                arrayOf(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-excel",
                    "text/csv",
                    "text/comma-separated-values",
                    "text/plain",
                    "*/*",
                )
            )
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()

/** 判断文件类型：xlsx 是 zip（首字节 PK），其余按 CSV/文本解析。 */
private fun parseExamTableBytes(bytes: ByteArray): List<List<String>>? {
    if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
        return parseXlsx(bytes)
    }
    return parseCsvRows(String(bytes, Charsets.UTF_8)).takeIf { it.isNotEmpty() }
}

private fun parseXlsx(bytes: ByteArray): List<List<String>>? {
    val entries = mutableMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
        while (true) {
            val entry = zis.nextEntry ?: break
            if (entry.isDirectory) continue
            val name = entry.name
            if (name.startsWith("xl/")) entries[name] = zis.readBytes()
        }
    }
    val shared = entries["xl/sharedStrings.xml"]
        ?.let { parseSharedStrings(String(it, Charsets.UTF_8)) }.orEmpty()
    val sheetKey = entries.keys.firstOrNull { it.startsWith("xl/worksheets/sheet") } ?: return null
    return parseSheetXml(String(entries.getValue(sheetKey), Charsets.UTF_8), shared)
}

private fun xmlDocument(text: String): org.w3c.dom.Document? = runCatching {
    val factory = DocumentBuilderFactory.newInstance()
    factory.isNamespaceAware = false
    factory.newDocumentBuilder().parse(InputSource(StringReader(text)))
}.getOrNull()

private fun parseSharedStrings(xml: String): List<String> {
    val doc = xmlDocument(xml) ?: return emptyList()
    val sis = doc.getElementsByTagName("si")
    val out = ArrayList<String>(sis.length)
    for (i in 0 until sis.length) {
        val si = sis.item(i) as? Element ?: continue
        val ts = si.getElementsByTagName("t")
        val sb = StringBuilder()
        for (j in 0 until ts.length) sb.append(ts.item(j).textContent.orEmpty())
        out += sb.toString()
    }
    return out
}

private fun parseSheetXml(xml: String, shared: List<String>): List<List<String>> {
    val doc = xmlDocument(xml) ?: return emptyList()
    val rows = doc.getElementsByTagName("row")
    val out = ArrayList<List<String>>()
    for (r in 0 until rows.length) {
        val rowEl = rows.item(r) as? Element ?: continue
        val cells = rowEl.getElementsByTagName("c")
        val map = sortedMapOf<Int, String>()
        for (ci in 0 until cells.length) {
            val c = cells.item(ci) as? Element ?: continue
            val col = columnIndex(c.getAttribute("r"))
            if (col < 0) continue
            val type = c.getAttribute("t")
            val value = when (type) {
                "s" -> {
                    val idx = c.getElementsByTagName("v").item(0)?.textContent?.trim()?.toIntOrNull()
                    idx?.let { shared.getOrNull(it) }.orEmpty()
                }
                "inlineStr" -> {
                    val ts = c.getElementsByTagName("t")
                    buildString { for (k in 0 until ts.length) append(ts.item(k).textContent.orEmpty()) }
                }
                else -> c.getElementsByTagName("v").item(0)?.textContent.orEmpty()
            }
            map[col] = value.trim()
        }
        if (map.isNotEmpty()) {
            val list = MutableList(map.lastKey() + 1) { "" }
            map.forEach { (k, v) -> list[k] = v }
            out += list
        }
    }
    return out
}

/** "A1" → 0，"AA3" → 26 */
private fun columnIndex(ref: String): Int {
    var v = 0
    for (ch in ref) {
        when {
            ch in 'A'..'Z' -> v = v * 26 + (ch - 'A' + 1)
            ch in 'a'..'z' -> v = v * 26 + (ch - 'a' + 1)
            else -> break
        }
    }
    return v - 1
}
