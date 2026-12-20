package com.hospitalpayroll.paystrip

import com.hospitalpayroll.paystrip.data.importexport.ExportCenterEngine
import com.hospitalpayroll.paystrip.data.importexport.ExportColumnPreset
import com.hospitalpayroll.paystrip.data.importexport.ExportSpec
import com.hospitalpayroll.paystrip.data.repository.AppPreferencesState
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.data.repository.PayrollRepository
import com.hospitalpayroll.paystrip.domain.engine.PayrollCalculationEngine
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class Phase2ExportAndDeviceTest {

    @Test
    fun csvFormulaInjectionSanitizesDangerousPrefixes() {
        assertEquals("'=SUM(A1:A2)", ExportCenterEngine.sanitizeSpreadsheetCell("=SUM(A1:A2)"))
        assertEquals("'+cmd", ExportCenterEngine.sanitizeSpreadsheetCell("+cmd"))
        assertEquals("'-100", ExportCenterEngine.sanitizeSpreadsheetCell("-100"))
        assertEquals("'@admin", ExportCenterEngine.sanitizeSpreadsheetCell("@admin"))
        assertEquals("Nursing", ExportCenterEngine.sanitizeSpreadsheetCell("Nursing"))
    }

    @Test
    fun xlsxBuilderGeneratesValidMultiSheetOpenXmlArchive() {
        val summary = PayrollCalculationEngine.calculateRun(
            period = CityCareSeedData.decemberPeriod,
            run = CityCareSeedData.decemberRun,
            employees = CityCareSeedData.employees,
            inputsByEmployeeId = CityCareSeedData.decemberInputs.associateBy { it.employeeId },
            approvedArrearsByEmployeeId = emptyMap(),
            rules = CityCareSeedData.defaultRules
        )
        val preview = ExportCenterEngine.buildPreview(
            spec = ExportSpec(
                dataset = ExportDatasetType.PAYROLL_REGISTER,
                format = ExportFormat.XLSX,
                periodId = "2026-12",
                periodLabel = "December 2026",
                columnPreset = ExportColumnPreset.ESSENTIAL
            ),
            employees = CityCareSeedData.employees,
            summary = summary,
            allPayslips = emptyList(),
            attendanceDays = emptyList(),
            revisions = emptyList(),
            auditEvents = emptyList(),
            importBatches = emptyList(),
            includePaise = false,
            canViewAudit = true
        )

        val bytes = ExportCenterEngine.buildXlsxBytes(preview, PayrollRunState.DRAFT)
        assertTrue(bytes.isNotEmpty())

        val entries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries += entry.name
                entry = zis.nextEntry
            }
        }
        assertTrue("[Content_Types].xml" in entries)
        assertTrue("xl/workbook.xml" in entries)
        assertTrue("xl/worksheets/sheet1.xml" in entries)
        assertTrue("xl/worksheets/sheet2.xml" in entries)
    }

    @Test
    fun attendanceJoinPreservesOneRowPerEmployeeAndIsolatesUnknownIds() {
        val emps = CityCareSeedData.employees
        val summary = PayrollCalculationEngine.calculateRun(
            period = CityCareSeedData.decemberPeriod,
            run = CityCareSeedData.decemberRun,
            employees = emps,
            inputsByEmployeeId = CityCareSeedData.decemberInputs.associateBy { it.employeeId },
            approvedArrearsByEmployeeId = emptyMap(),
            rules = CityCareSeedData.defaultRules
        )

        val firstId = emps.first().employeeId
        val days = listOf(
            AttendanceDayRecord("${firstId}|2026-12-01", firstId, "2026-12", LocalDate.of(2026, 12, 1), AttendanceDayState.PRESENT, InputSourceMethod.BUILT_IN_INPUT, "ATT-1", true, "Asha", "16 Dec"),
            AttendanceDayRecord("${firstId}|2026-12-02", firstId, "2026-12", LocalDate.of(2026, 12, 2), AttendanceDayState.PRESENT, InputSourceMethod.BUILT_IN_INPUT, "ATT-1", true, "Asha", "16 Dec"),
            AttendanceDayRecord("${firstId}|2026-12-03", firstId, "2026-12", LocalDate.of(2026, 12, 3), AttendanceDayState.NOT_RECORDED, null, "", false, "System", "16 Dec"),
            AttendanceDayRecord("HSP-9999|2026-12-01", "HSP-9999", "2026-12", LocalDate.of(2026, 12, 1), AttendanceDayState.PRESENT, InputSourceMethod.IMPORT, "IMP-1", true, "Asha", "16 Dec")
        )

        val preview = ExportCenterEngine.buildPreview(
            spec = ExportSpec(dataset = ExportDatasetType.ATTENDANCE_SUMMARY, periodId = "2026-12"),
            employees = emps,
            summary = summary,
            allPayslips = emptyList(),
            attendanceDays = days,
            revisions = emptyList(),
            auditEvents = emptyList(),
            importBatches = emptyList(),
            includePaise = false,
            canViewAudit = false
        )

        assertEquals(summary.employeeResults.size, preview.totalRecordCount)
        assertEquals(listOf("HSP-9999"), preview.unmatchedAttendanceIds)
    }

    @Test
    fun auditExportRequiresAuditPermission() {
        val summary = PayrollCalculationEngine.calculateRun(
            period = CityCareSeedData.decemberPeriod,
            run = CityCareSeedData.decemberRun,
            employees = CityCareSeedData.employees,
            inputsByEmployeeId = emptyMap(),
            approvedArrearsByEmployeeId = emptyMap(),
            rules = CityCareSeedData.defaultRules
        )
        val preview = ExportCenterEngine.buildPreview(
            spec = ExportSpec(dataset = ExportDatasetType.AUDIT_REPORT),
            employees = CityCareSeedData.employees,
            summary = summary,
            allPayslips = emptyList(),
            attendanceDays = emptyList(),
            revisions = emptyList(),
            auditEvents = CityCareSeedData.initialAuditEvents(),
            importBatches = emptyList(),
            includePaise = false,
            canViewAudit = false
        )
        assertEquals(0, preview.totalRecordCount)
    }

    @Test
    fun registeredDeviceEncodingHandlesLongNamesRoundTrip() {
        val longName = "Meera's Samsung Galaxy A54 5G (SM-A546E/DS) shared with Ward B night-shift nursing station tablet group 3, Floor 2 East Wing"
        val devices = listOf(
            RegisteredDeviceInfo("DEV-1014", "Galaxy A54 5G", longName, "Active now", true),
            RegisteredDeviceInfo("DEV-21C9", "Unnamed device", "No custom name set", "2 days ago", false)
        )
        val encoded = PayrollRepository.encodeDevices(devices)
        val decoded = PayrollRepository.decodeDevices(encoded, "Fallback", "DEV-CURRENT")
        assertEquals(2, decoded.size)
        assertEquals(longName, decoded[0].fullDescription)
        assertEquals("Unnamed device", decoded[1].shortLabel)
    }

    @Test
    fun noticesFilterRoutesRequestsToIntendedRolesAndStaff() {
        val summary = PayrollCalculationEngine.calculateRun(
            period = CityCareSeedData.decemberPeriod,
            run = CityCareSeedData.decemberRun,
            employees = CityCareSeedData.employees,
            inputsByEmployeeId = emptyMap(),
            approvedArrearsByEmployeeId = emptyMap(),
            rules = CityCareSeedData.defaultRules
        )
        val users = CityCareSeedData.initialUsers()
        val meera = users.first { it.staffId == "HSP-1014" }
        val operator = users.first { it.role == UserRole.OPERATOR }
        val admin = users.first { it.role == UserRole.ADMIN }

        val seedNotices = CityCareSeedData.initialNotices()
        val personalAndAdHoc = listOf(
            AppNoticeRecord("N3", "Reply to your query", "Answered", null, true, false, "my_payslips", audienceTarget = "STAFF:HSP-1014", expiresDateIso = null),
            AppNoticeRecord("N4", "Other staff private reply", "Answered", null, true, false, "my_payslips", audienceTarget = "STAFF:HSP-1002", expiresDateIso = null)
        )

        val baseSnap = PayrollAppSnapshot(
            currentUser = meera,
            deviceId = "DEV-1",
            employees = CityCareSeedData.employees,
            revisions = emptyList(),
            periods = listOf(CityCareSeedData.decemberPeriod),
            activePeriod = CityCareSeedData.decemberPeriod,
            activeRun = CityCareSeedData.decemberRun,
            activeSummary = summary,
            novemberPayslips = emptyList(),
            allPayslips = emptyList(),
            arrears = emptyList(),
            payQuestions = emptyList(),
            users = users,
            auditEvents = emptyList(),
            notices = seedNotices + personalAndAdHoc,
            rules = CityCareSeedData.defaultRules,
            preferences = AppPreferencesState(),
            committedImportHashes = emptySet(),
            importBatches = emptyList()
        )

        // Employee sees ONLY own + All employees (never blocked staff or new sign-in security alerts)
        val meeraIds = baseSnap.noticesForCurrentUser().map { it.id }.toSet()
        assertEquals(setOf("NTC-04", "N3"), meeraIds)

        // Operator sees Operator notices + All employees
        val operatorIds = baseSnap.copy(currentUser = operator).noticesForCurrentUser().map { it.id }.toSet()
        assertEquals(setOf("NTC-01", "NTC-02", "NTC-04"), operatorIds)

        // Admin sees Admin notices + All employees
        val adminIds = baseSnap.copy(currentUser = admin).noticesForCurrentUser().map { it.id }.toSet()
        assertEquals(setOf("NTC-03", "NTC-04"), adminIds)
    }

    @Test
    fun ruleRevisionOrderingAndGujaratiStringParityHold() {
        assertEquals(0, PayrollRepository.parseRuleRevisionOrder("RULE-2026-04"))
        assertEquals(1, PayrollRepository.parseRuleRevisionOrder("RULE-2027-01"))
        assertEquals(12, PayrollRepository.parseRuleRevisionOrder("RULE-2027-12"))

        val projectRoot = listOf(File("."), File("..")).firstOrNull {
            File(it, "src/main/res/values/strings.xml").exists() || File(it, "app/src/main/res/values/strings.xml").exists()
        } ?: error("Could not locate app res directory from working dir ${File(".").absolutePath}")

        val enFile = if (File(projectRoot, "src/main/res/values/strings.xml").exists()) {
            File(projectRoot, "src/main/res/values/strings.xml")
        } else {
            File(projectRoot, "app/src/main/res/values/strings.xml")
        }
        val guFile = File(enFile.parentFile.parentFile, "values-gu/strings.xml")
        assertTrue("English strings.xml missing", enFile.exists())
        assertTrue("Gujarati strings.xml missing", guFile.exists())

        fun parseStringResources(file: File): Map<String, String> {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            val out = linkedMapOf<String, String>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as org.w3c.dom.Element
                out[el.getAttribute("name")] = el.textContent.trim()
            }
            return out
        }

        val enMap = parseStringResources(enFile)
        val guMap = parseStringResources(guFile)
        assertTrue("Expected comprehensive localized keys (>200), got ${enMap.size}", enMap.size >= 200)
        assertEquals("English and Gujarati string key sets must match", enMap.keys, guMap.keys)

        val formatSpecRegex = Regex("%\\d+\\$[sd]")
        enMap.forEach { (key, enVal) ->
            val guVal = guMap.getValue(key)
            assertTrue("Blank Gujarati translation for $key", guVal.isNotBlank())
            val enSpecs = formatSpecRegex.findAll(enVal).map { it.value }.sorted().toList()
            val guSpecs = formatSpecRegex.findAll(guVal).map { it.value }.sorted().toList()
            assertEquals("Format specifiers mismatch for key $key", enSpecs, guSpecs)
        }
    }
}
