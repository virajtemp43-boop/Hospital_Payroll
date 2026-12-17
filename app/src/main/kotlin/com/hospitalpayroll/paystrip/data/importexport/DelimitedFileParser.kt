package com.hospitalpayroll.paystrip.data.importexport

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.hospitalpayroll.paystrip.domain.engine.TabularRowInput
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.ZipInputStream

data class ParsedSpreadsheet(
    val fileName: String,
    val contentHash: String,
    val headers: List<String>,
    val rows: List<List<String>>
)

/**
 * Memory-bounded streaming CSV/TSV and safe minimal XLSX parser.
 * Protects against oversized files, zip bombs, and CSV formula injection.
 */
object DelimitedFileParser {

    private const val MAX_BYTES = 2 * 1024 * 1024L // 2 MB
    private const val MAX_ROWS = 2000

    fun parseUri(context: Context, uri: Uri): Result<ParsedSpreadsheet> = runCatching {
        val resolver = context.contentResolver
        var fileName = "import_file"
        var fileSize = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) fileSize = cursor.getLong(sizeIdx)
            }
        }
        if (fileSize > MAX_BYTES) {
            error("File exceeds 2 MB safety limit.")
        }

        val bytes = resolver.openInputStream(uri)?.use { readBounded(it) }
            ?: error("Could not open selected file.")
        val hash = sha256(bytes)

        val lower = fileName.lowercase()
        val table = when {
            lower.endsWith(".xlsx") -> parseXlsx(bytes.inputStream())
            lower.endsWith(".csv") || lower.endsWith(".tsv") || lower.endsWith(".txt") ->
                parseDelimited(bytes.inputStream(), if (lower.endsWith(".tsv")) '\t' else ',')
            else -> error("Unsupported file type. Choose a CSV or XLSX file.")
        }

        if (table.isEmpty()) error("The selected file contains no rows.")
        val headers = table.first().mapIndexed { i, h -> h.ifBlank { "Column_${i + 1}" } }
        val dataRows = table.drop(1).filter { row -> row.any { it.isNotBlank() } }
        ParsedSpreadsheet(
            fileName = fileName,
            contentHash = hash,
            headers = headers,
            rows = dataRows
        )
    }

    fun buildSampleDecemberImport(): ParsedSpreadsheet {
        val csv = """
            Emp_ID,Name,Days,OT_Hrs,Unpaid_Leave
            HSP-1002,Kiran Desai,28,4,0
            HSP-1003,Dev Desai,31,0,0
            HSP-1019,Nisha Mehta,31,0,0
            HSP-10X9,Unknown Staff,30,2,0
            HSP-1031,Imran Vora,31,44,0
            HSP-1008,Farah Desai,31,0,0
            HSP-1024,Tara Mehta,31,0,0
        """.trimIndent()
        val bytes = csv.toByteArray(StandardCharsets.UTF_8)
        val table = parseDelimited(bytes.inputStream(), ',')
        return ParsedSpreadsheet(
            fileName = "december_overtime.csv",
            contentHash = sha256(bytes),
            headers = table.first(),
            rows = table.drop(1)
        )
    }

    fun mapRows(
        spreadsheet: ParsedSpreadsheet,
        empIdColIndex: Int,
        daysColIndex: Int,
        otColIndex: Int,
        leaveColIndex: Int?
    ): List<TabularRowInput> = spreadsheet.rows.mapIndexed { idx, row ->
        TabularRowInput(
            rowNumber = idx + 2,
            employeeId = sanitizeCell(row.getOrNull(empIdColIndex).orEmpty()),
            payableDaysRaw = sanitizeCell(row.getOrNull(daysColIndex).orEmpty()),
            overtimeHoursRaw = sanitizeCell(row.getOrNull(otColIndex).orEmpty()),
            unpaidLeaveDaysRaw = if (leaveColIndex != null) sanitizeCell(row.getOrNull(leaveColIndex).orEmpty()) else "0"
        )
    }

    internal fun parseDelimited(input: InputStream, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { reader ->
            var line = reader.readLine()
            while (line != null && rows.size <= MAX_ROWS) {
                if (line.isNotBlank()) {
                    rows.add(splitCsvLine(line, delimiter))
                }
                line = reader.readLine()
            }
        }
        return rows
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    internal fun parseXlsx(input: InputStream): List<List<String>> {
        var sharedStrings = emptyList<String>()
        var sheetXmlBytes: ByteArray? = null

        ZipInputStream(BufferedInputStream(input)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                when (entry.name) {
                    "xl/sharedStrings.xml" -> sharedStrings = parseSharedStrings(readBounded(zip))
                    "xl/worksheets/sheet1.xml" -> sheetXmlBytes = readBounded(zip)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val sheetBytes = sheetXmlBytes ?: error("No worksheet found inside XLSX file.")
        return parseWorksheetXml(sheetBytes, sharedStrings)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val strings = mutableListOf<String>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(bytes.inputStream(), "UTF-8")
        }
        var current = StringBuilder()
        var insideSi = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "si") {
                    insideSi = true
                    current = StringBuilder()
                }
                XmlPullParser.TEXT -> if (insideSi) current.append(parser.text)
                XmlPullParser.END_TAG -> if (parser.name == "si") {
                    strings.add(current.toString())
                    insideSi = false
                }
            }
            event = parser.next()
        }
        return strings
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(bytes.inputStream(), "UTF-8")
        }
        var currentRow = mutableListOf<String>()
        var currentCellType: String? = null
        var currentCellRef: String? = null
        var currentValue = StringBuilder()
        var inValue = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && rows.size <= MAX_ROWS) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        currentCellType = parser.getAttributeValue(null, "t")
                        currentCellRef = parser.getAttributeValue(null, "r")
                        currentValue = StringBuilder()
                    }
                    "v", "t" -> inValue = true
                }
                XmlPullParser.TEXT -> if (inValue) currentValue.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val raw = currentValue.toString().trim()
                        val resolved = when (currentCellType) {
                            "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            else -> raw
                        }
                        val colIdx = columnIndexFromRef(currentCellRef)
                        if (colIdx != null) {
                            while (currentRow.size < colIdx) currentRow.add("")
                        }
                        currentRow.add(resolved)
                    }
                    "row" -> if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnIndexFromRef(ref: String?): Int? {
        if (ref.isNullOrBlank()) return null
        var col = 0
        for (ch in ref) {
            if (!ch.isLetter()) break
            col = col * 26 + (ch.uppercaseChar() - 'A' + 1)
        }
        return if (col > 0) col - 1 else null
    }

    private fun sanitizeCell(value: String): String {
        val trimmed = value.trim()
        return if (trimmed.startsWith("=") || trimmed.startsWith("+") || trimmed.startsWith("@")) {
            trimmed.drop(1)
        } else {
            trimmed
        }
    }

    private fun readBounded(stream: InputStream): ByteArray {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_BYTES) error("File exceeds 2 MB safety limit.")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
