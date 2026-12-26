package io.github.andreygladkov.inkbrowser

import android.webkit.MimeTypeMap
import io.github.andreygladkov.inkbrowser.downloads.FileOffer
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class FileOfferTest {
    @Before
    fun knowTypes() = shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("pdf", "application/pdf")

    private fun name(url: String, disposition: String? = null, type: String = "") =
        FileOffer.of(url, listOfNotNull(disposition?.let { "content-disposition" to it }, "Content-Type" to type).toMap()).name

    @Test
    fun `a file is named by the site, then by its address`() {
        val url = "https://a.com/get/%D0%A1%D1%87%D1%91%D1%82.pdf?id=1"
        assertEquals("Счёт.pdf", name(url))
        assertEquals("b c.pdf", name(url, """attachment; filename="b c.pdf""""))
        assertEquals("a\"b.pdf", name(url, """attachment; filename="a\"b.pdf""""))
        assertEquals("b.pdf", name(url, "attachment; filename=b.pdf"))
        assertEquals("Чек + 5%.pdf", name(url, """attachment; filename="x.pdf"; filename*=UTF-8''%D0%A7%D0%B5%D0%BA%20+%205%25.pdf"""))
        assertEquals("x.pdf", name(url, """attachment; filename*=nonsense''%D0; filename="x.pdf""""))
        assertEquals("passwd", name(url, """attachment; filename="../../etc/passwd""""))
        assertEquals("Report[1]|a.pdf", name("https://a.com/x/Report[1]|a.pdf?b=/c.zip#d/e"))
        listOf("https://a.com/", "https://a.com", "data:text/plain,a/b").forEach { assertEquals("file", name(it)) }
    }

    @Test
    fun `a name without an extension gets that of its type`() {
        assertEquals("report.pdf", name("https://a.com/report", type = "application/pdf; charset=x"))
        assertEquals("report.v2", name("https://a.com/report.v2", type = "application/pdf"))
    }

    @Test
    fun `the size of a packed answer is not that of the file`() {
        assertEquals(5L, FileOffer.of("https://a.com/a", mapOf("Content-Length" to "5")).size)
        assertNull(FileOffer.of("https://a.com/a", mapOf("Content-Length" to "5", "content-encoding" to "gzip")).size)
        assertNull(FileOffer.of("https://a.com/a", mapOf("Content-Length" to "-1")).size)
    }
}
