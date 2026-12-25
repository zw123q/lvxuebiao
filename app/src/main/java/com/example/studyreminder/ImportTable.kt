package com.example.studyreminder

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.NodeList

/** Minimal RFC 4180 CSV / TSV reader (quoted fields, CRLF, BOM). */
object CsvReader {
    fun parse(input: String): List<List<String>> {
        val text = input.removePrefix("\uFEFF")
        val delimiter = detectDelimiter(text)
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var index = 0
        fun finishField() {
            row.add(field.toString())
            field.setLength(0)
        }
        fun finishRow() {
            finishField()
            if (row.any { it.isNotBlank() }) rows.add(row.map { it.trim() })
            row = ArrayList()
        }
        while (index < text.length) {
            val ch = text[index]
            if (inQuotes) {
                if (ch == '"') {
                    if (index + 1 < text.length && text[index + 1] == '"') {
                        field.append('"')
                        index += 1
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> finishField()
                    '\r' -> {
                        if (index + 1 < text.length && text[index + 1] == '\n') index += 1
                        finishRow()
                    }
                    '\n' -> finishRow()
                    else -> field.append(ch)
                }
            }
            index += 1
        }
        if (field.isNotEmpty() || row.isNotEmpty()) finishRow()
        val width = rows.maxOfOrNull { it.size } ?: 0
        return rows.map { it + List(width - it.size) { "" } }
    }

    private fun detectDelimiter(text: String): Char {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        val counts = listOf(',', '\t', ';').associateWith { sep ->
            firstLine.count { it == sep }
        }
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
    }
}

/**
 * Tiny XLSX reader working on the zipped Open XML spreadsheet directly:
 * sharedStrings.xml + the first worksheet.xml. No third-party dependency.
 */
object XlsxReader {
    fun read(input: InputStream): List<List<String>> {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(BufferedInputStream(input)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name.startsWith("xl/") && entry.name.endsWith(".xml")) {
                    entries[entry.name] = zip.readBytes()
                }
                zip.closeEntry()
            }
        }
        val sharedBytes = entries["xl/sharedStrings.xml"]
        val shared = sharedBytes?.let { parseSharedStrings(it) }.orEmpty()
        val sheetName = when {
            entries.containsKey("xl/worksheets/sheet1.xml") -> "xl/worksheets/sheet1.xml"
            else -> entries.keys.filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
                .minOrNull() ?: error("Excel 文件里没有找到工作表")
        }
        return parseSheet(entries.getValue(sheetName), shared)
    }

    private fun parseSharedStrings(xml: ByteArray): List<String> {
        val doc = parseXml(xml)
        val result = ArrayList<String>()
        val nodes = doc.getElementsByTagName("si")
        for (i in 0 until nodes.length) {
            result.add(allText(nodes.item(i)))
        }
        return result
    }

    private fun parseSheet(xml: ByteArray, shared: List<String>): List<List<String>> {
        val doc = parseXml(xml)
        val rowNodes = doc.getElementsByTagName("row")
        val rows = ArrayList<List<String>>()
        for (r in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(r) as? Element ?: continue
            val cells = rowEl.getElementsByTagName("c")
            val values = sortedMapOf<Int, String>()
            var nextColumn = 0
            for (c in 0 until cells.length) {
                val cell = cells.item(c) as? Element ?: continue
                val ref = cell.getAttribute("r")
                val type = cell.getAttribute("t")
                val raw = when (type) {
                    "s" -> cell.getElementsByTagName("v").item(0)?.textContent?.trim()
                        ?.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                    "inlineStr" -> allText(cell.getElementsByTagName("is").item(0))
                    "b" -> if (cell.getElementsByTagName("v").item(0)?.textContent == "1") "TRUE" else "FALSE"
                    else -> cell.getElementsByTagName("v").item(0)?.textContent.orEmpty()
                }
                // Some generators omit the optional r="A1" reference. Then
                // cells are simply consecutive from column A.
                val column = if (ref.isBlank()) nextColumn else columnIndex(ref)
                values[column] = raw
                nextColumn = column + 1
            }
            if (values.isNotEmpty()) {
                val max = values.keys.maxOrNull() ?: 0
                val row = MutableList(max + 1) { "" }
                values.forEach { (col, value) -> if (col < row.size) row[col] = value.trim() }
                rows.add(row)
            }
        }
        val width = rows.maxOfOrNull { it.size } ?: 0
        return rows.map { it + List(width - it.size) { "" } }
    }

    private fun parseXml(bytes: ByteArray) =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
            .newDocumentBuilder().parse(ByteArrayInputStream(bytes))

    private fun allText(node: Node?): String {
        if (node == null) return ""
        val builder = StringBuilder()
        val texts = (node as? Element)?.getElementsByTagName("t") ?: return node.textContent.orEmpty()
        for (i in 0 until texts.length) builder.append(texts.item(i).textContent.orEmpty())
        return builder.toString()
    }

    private fun columnIndex(reference: String): Int {
        var value = 0
        var found = false
        for (ch in reference) {
            if (ch in 'A'..'Z' || ch in 'a'..'z') {
                value = value * 26 + (ch.uppercaseChar() - 'A' + 1)
                found = true
            } else if (found) {
                break
            }
        }
        return (value - 1).coerceAtLeast(0)
    }
}

data class TableConversion(
    val text: String,
    val planTitle: String,
    val error: String? = null
)

/**
 * Converts a schedule table (CSV / Excel first sheet) into the same human
 * line format that PlanTextParser already understands. This keeps one parser
 * and one editable preview for all three import sources.
 */
object TablePlanConverter {
    private val timeRange = Regex("""^\s*([01]?\d|2[0-3])[:：]([0-5]\d)\s*[-–—~〜至到]\s*([01]?\d|2[0-3])[:：]([0-5]\d)\s*$""")
    private val singleTime = Regex("""^\s*([01]?\d|2[0-3])[:：]([0-5]\d)(?::[0-5]\d)?\s*$""")
    private val numericTime = Regex("""^\s*(\d{1,2}):(\d{2})(?::\d{2})?\s*$""")

    private val aliases = mapOf(
        "start" to listOf("开始", "开始时间", "起始时间", "起始", "start", "starttime", "from"),
        "end" to listOf("结束", "结束时间", "截止时间", "end", "endtime", "to", "until"),
        "range" to listOf("时间", "时段", "时间段", "period", "time", "timerange"),
        "days" to listOf("星期", "重复", "重复星期", "星期几", "星期/重复", "day", "days", "weekdays", "repeat"),
        "title" to listOf("任务", "标题", "内容", "科目", "名称", "安排", "title", "task", "subject"),
        "standard" to listOf("完成标准", "标准", "要求", "说明", "standard", "completionstandard")
    )

    fun convert(rows: List<List<String>>, fileName: String): TableConversion {
        val title = fileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim()
            .ifBlank { "我的学习计划" }.take(40)
        if (rows.isEmpty()) return TableConversion("", title, "文件是空的")

        var headerIndex = -1
        var columns: Map<String, Int> = emptyMap()
        for (rowIndex in rows.indices.take(8)) {
            val normalized = rows[rowIndex].map { normalizeHeader(it) }
            val found = HashMap<String, Int>()
            normalized.forEachIndexed { col, header ->
                aliases.forEach { (key, names) ->
                    if (header in names.map { normalizeHeader(it) } && key !in found) found[key] = col
                }
            }
            if ((("range" in found) || ("start" in found && "title" in found)) && "title" in found) {
                headerIndex = rowIndex
                columns = found
                break
            }
        }
        if (headerIndex < 0) {
            return TableConversion("", title, "未找到表头。需要有“时间/开始时间”和“任务”列。")
        }

        val lines = ArrayList<String>()
        for (row in rows.drop(headerIndex + 1)) {
            if (row.all { it.isBlank() }) continue
            fun cell(key: String): String = columns[key]?.let { row.getOrNull(it).orEmpty() }.orEmpty().trim()
            val days = cell("days")
            val titleCell = cell("title").replace(Regex("\\s+"), " ")
            val timeCell = when {
                cell("range").isNotBlank() -> normalizeTime(cell("range"))
                cell("start").isNotBlank() && cell("end").isNotBlank() -> {
                    val start = normalizeTime(cell("start"))
                    val end = normalizeTime(cell("end"))
                    if (start.isNotBlank() && end.isNotBlank()) "$start-$end" else start
                }
                cell("start").isNotBlank() -> normalizeTime(cell("start"))
                else -> ""
            }
            val line = listOf(days, timeCell, titleCell).filter { it.isNotBlank() }.joinToString(" ")
            if (line.isBlank()) continue
            val standard = cell("standard")
            lines.add(if (standard.isNotBlank()) "$line | $standard" else line)
        }
        if (lines.isEmpty()) return TableConversion("", title, "表格里没有任务行")
        return TableConversion("# $title\n" + lines.joinToString("\n"), title)
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("""[\s_（）()：:]"""), "")

    private fun normalizeTime(raw: String): String {
        val text = raw.trim()
        timeRange.matchEntire(text)?.let { match ->
            return "${pad(match.groupValues[1])}:${match.groupValues[2]}-${pad(match.groupValues[3])}:${match.groupValues[4]}"
        }
        numericTime.matchEntire(text)?.let { match ->
            return "${pad(match.groupValues[1])}:${match.groupValues[2]}"
        }
        // Excel stores a time as a fraction of a day (08:00 => 0.3333…).
        val fraction = text.toDoubleOrNull()
        if (fraction != null && fraction >= 0.0 && fraction < 1.0) {
            val minutes = Math.round(fraction * 24 * 60).toInt().coerceIn(0, 1439)
            return String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60)
        }
        return text
    }

    private fun pad(value: String): String = value.padStart(2, '0')
}
