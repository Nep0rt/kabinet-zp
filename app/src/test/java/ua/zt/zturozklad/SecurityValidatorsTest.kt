package ua.zt.zturozklad

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.zt.zturozklad.data.security.SecurityValidators
import java.io.File
import java.io.IOException

class SecurityValidatorsTest {

    @Test
    fun blocksSsrfAndHttpDowngradeOnInternalUrls() {
        assertTrue(SecurityValidators.isAllowedInternalUrl("https://cabinet.ztu.edu.ua/student/fee", "cabinet.ztu.edu.ua"))
        assertTrue(SecurityValidators.isAllowedInternalUrl("https://rozklad.ztu.edu.ua/schedule/group?id=587", "rozklad.ztu.edu.ua"))

        assertFalse(SecurityValidators.isAllowedInternalUrl("http://cabinet.ztu.edu.ua/student/fee"))
        assertFalse(SecurityValidators.isAllowedInternalUrl("https://evil.com/steal?next=cabinet.ztu.edu.ua"))
        assertFalse(SecurityValidators.isAllowedInternalUrl("https://cabinet.ztu.edu.ua.evil.com/login"))
        assertFalse(SecurityValidators.isAllowedInternalUrl("https://rozklad.ztu.edu.ua/x", "cabinet.ztu.edu.ua"))
    }

    @Test
    fun blocksDangerousIntentSchemesInExternalUrls() {
        assertTrue(SecurityValidators.isSafeExternalWebUrl("https://meet.google.com/abc-defg-hij"))
        assertTrue(SecurityValidators.isSafeExternalWebUrl("https://learn.ztu.edu.ua/course/view.php?id=1"))

        assertFalse(SecurityValidators.isSafeExternalWebUrl("javascript:alert(1)"))
        assertFalse(SecurityValidators.isSafeExternalWebUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(SecurityValidators.isSafeExternalWebUrl("file:///etc/passwd"))
        assertFalse(SecurityValidators.isSafeExternalWebUrl("content://ua.zt.zturozklad.fileprovider/downloads/doc.pdf"))
        assertFalse(SecurityValidators.isSafeExternalWebUrl("tel:*21*123456#"))
        assertFalse(SecurityValidators.isSafeExternalWebUrl("https://meet.google.com/a b"))
    }

    @Test
    fun validatesPdfMagicBytesAndPreventsPathTraversal() {
        assertTrue(SecurityValidators.isValidPdfBytes("%PDF-1.7\nbody".toByteArray()))
        assertFalse(SecurityValidators.isValidPdfBytes("<html>not pdf</html>".toByteArray()))
        assertFalse(SecurityValidators.isValidPdfBytes(ByteArray(0)))

        val tmpDir = File(System.getProperty("java.io.tmpdir"), "ztu_sec_test").apply { mkdirs() }
        val resolved = SecurityValidators.resolveSafeChildFile(tmpDir, "../../etc/passwd")
        assertTrue(resolved.canonicalPath.startsWith(tmpDir.canonicalPath + File.separator))
        assertFalse(resolved.name.contains(".."))
    }

    @Test
    fun sanitizesMultipartUploadFileNamesAndBoundsTextResponses() {
        val clean = SecurityValidators.sanitizeUploadFileName("../../bad\"name\r\n.exe")
        assertFalse(clean.contains(".."))
        assertFalse(clean.contains("\""))
        assertFalse(clean.contains("\r"))
        assertTrue(clean.endsWith(".pdf"))

        val okBody = "Привіт".toResponseBody("text/html; charset=utf-8".toMediaType())
        assertEquals("Привіт", SecurityValidators.readBoundedText(okBody, maxBytes = 64))

        val hugeBody = "A".repeat(100).toResponseBody("text/html".toMediaType())
        var threw = false
        try {
            SecurityValidators.readBoundedText(hugeBody, maxBytes = 50)
        } catch (_: IOException) {
            threw = true
        }
        assertTrue(threw)

        val h1 = SecurityValidators.stableCacheKeyHash("https://rozklad.ztu.edu.ua/schedule/group?id=587")
        val h2 = SecurityValidators.stableCacheKeyHash("https://rozklad.ztu.edu.ua/schedule/group?id=588")
        assertEquals(24, h1.length)
        assertNotEquals(h1, h2)
    }
}
