package com.hospitalpayroll.paystrip

import com.google.zxing.BarcodeFormat
import com.google.zxing.oned.Code128Writer
import com.google.zxing.qrcode.QRCodeWriter
import com.hospitalpayroll.paystrip.data.security.PasswordHasher
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import com.hospitalpayroll.paystrip.ui.theme.LocalizationDigits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAndBarcodeTest {

    @Test
    fun `pbkdf2 password hashing verifies matching password and rejects wrong password`() {
        val salt1 = PasswordHasher.generateSalt()
        val salt2 = PasswordHasher.generateSalt()
        assertNotEquals(salt1, salt2)

        val hash = PasswordHasher.hashPassword("Pass@1234", salt1)
        assertTrue(PasswordHasher.verify("Pass@1234", salt1, hash))
        assertFalse(PasswordHasher.verify("Wrong@1234", salt1, hash))
        assertFalse(PasswordHasher.verify("Pass@1234", salt2, hash))
        assertFalse(PasswordHasher.verify("Pass@1234", "", hash))
    }

    @Test
    fun `password strength validation enforces length letter and digit`() {
        assertNotNull(PasswordHasher.validateNewPasswordStrength("Short1"))
        assertNotNull(PasswordHasher.validateNewPasswordStrength("NoDigitsHere"))
        assertNotNull(PasswordHasher.validateNewPasswordStrength("12345678"))
        assertNull(PasswordHasher.validateNewPasswordStrength("Pass@1234"))
    }

    @Test
    fun `all 48 seeded staff have unique employee ids and scannable barcode codes`() {
        val employees = CityCareSeedData.employees
        assertEquals(48, employees.size)
        assertEquals(48, employees.map { it.employeeId }.toSet().size)
        assertEquals(48, employees.map { it.barcodeCode }.toSet().size)

        val writer128 = Code128Writer()
        val qrWriter = QRCodeWriter()

        employees.take(5).forEach { emp ->
            assertEquals("CC-${emp.employeeId}", emp.barcodeCode)
            val matrix128 = writer128.encode(emp.barcodeCode, BarcodeFormat.CODE_128, 360, 72)
            assertTrue(matrix128.width >= 60)
            var darkBars = 0
            var lightBars = 0
            for (x in 0 until matrix128.width) {
                if (matrix128[x, 0]) darkBars++ else lightBars++
            }
            assertTrue(darkBars > 0 && lightBars > 0)

            val qrPayload = "CITYCARE|${emp.barcodeCode}|${emp.employeeId}|${emp.fullName}"
            val qrMatrix = qrWriter.encode(qrPayload, BarcodeFormat.QR_CODE, 256, 256)
            assertEquals(256, qrMatrix.width)
            assertEquals(256, qrMatrix.height)
        }
    }

    @Test
    fun `gujarati numeral localization converts metrics while preserving staff codes and parses gujarati input`() {
        assertEquals(
            "₹૪૦,૪૫૦ • ૪૮ સ્ટાફ (HSP-1014 / CC-HSP-1014)",
            LocalizationDigits.localizeDisplayNumbers("₹40,450 • 48 સ્ટાફ (HSP-1014 / CC-HSP-1014)", "gu")
        )
        assertEquals("₹40,450", LocalizationDigits.localizeDisplayNumbers("₹40,450", "en"))
        assertEquals(MoneyFormatter.ofRupees(40450), MoneyFormatter.ofString("₹૪૦,૪૫૦"))
    }
}
