package com.hospitalpayroll.paystrip

import com.hospitalpayroll.paystrip.data.importexport.DelimitedFileParser
import com.hospitalpayroll.paystrip.domain.engine.InputValidationEngine
import com.hospitalpayroll.paystrip.domain.model.ImportRowVerdict
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CsvAndSeedTest {

    @Test
    fun `sample import parses and validates expected accepted warning and rejected counts`() {
        val sheet = DelimitedFileParser.buildSampleDecemberImport()
        val mapped = DelimitedFileParser.mapRows(sheet, 0, 2, 3, 4)
        val preview = InputValidationEngine.validateImportBatch(
            batchId = "IMP-2026-12-TEST",
            fileName = sheet.fileName,
            contentHash = sheet.contentHash,
            headers = sheet.headers,
            rawRows = mapped,
            employeesById = CityCareSeedData.employees.associateBy { it.employeeId },
            period = CityCareSeedData.decemberPeriod,
            committedHashes = emptySet()
        )
        assertEquals(5, preview.acceptedCount)
        assertEquals(1, preview.warningCount)
        assertEquals(1, preview.rejectedCount)
        assertEquals(ImportRowVerdict.REJECTED, preview.rows[3].verdict)
        assertEquals(ImportRowVerdict.WARNING, preview.rows[4].verdict)
        assertFalse(preview.duplicateBatchDetected)
    }
}
