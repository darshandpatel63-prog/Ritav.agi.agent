package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserDomExtractionTest {

    @Test
    fun extractsVisibleControlsLabelsAndDecodedTextOnly() {
        val html = """
            <!doctype html>
            <html>
              <head>
                <title>Docs &amp; Guide</title>
                <script><h1>Script-injected fake heading</h1><button>Fake action</button></script>
                <style>.hidden { display: none; }</style>
              </head>
              <body>
                <!-- <h1>Commented heading</h1> -->
                <h1>Welcome &amp; Learn &#128512;</h1>
                <h2 hidden>Hidden heading</h2>
                <div aria-hidden="true"><h2>Hidden section heading</h2></div>
                <button aria-label="Close panel"></button>
                <button style='display:none'>Hidden button</button>
                <label for="email">Email &amp; contact</label>
                <input id="email" name="email" type="email" />
                <input type="password" name="password" />
                <input type="hidden" name="csrf_token" />
                <input type="file" id="upload" />
                <input type="text" name="payment_card_number" />
                <input type="text" name="display_name" aria-hidden="true" />
                <a href="/guide"><span>Open &lt;docs&gt;</span></a>
                <a href="javascript:alert(1)">Unsafe link</a>
                <a href="data:text/html,hello">Data link</a>
              </body>
            </html>
        """.trimIndent()

        val summary = ComputerUseAndCodingEngine.extractDomAccessibilityElements(html)

        assertEquals("Docs & Guide", summary.title)
        assertTrue(summary.elements.any { it == "[H1] Welcome & Learn 😀" })
        assertTrue(summary.elements.any { it == "[BUTTON] Close panel" })
        assertTrue(summary.elements.any { it.contains("[INPUT:email] #email") && it.contains("Label: Email & contact") })
        assertTrue(summary.elements.any { it == "[LINK] Open <docs> → /guide" })
        assertFalse(summary.elements.any { it.contains("Script-injected") })
        assertFalse(summary.elements.any { it.contains("Hidden heading") })
        assertFalse(summary.elements.any { it.contains("Hidden section heading") })
        assertFalse(summary.elements.any { it.contains("Hidden button") })
        assertFalse(summary.elements.any { it.contains("password") })
        assertFalse(summary.elements.any { it.contains("csrf") })
        assertFalse(summary.elements.any { it.contains("upload") })
        assertFalse(summary.elements.any { it.contains("payment_card") })
        assertFalse(summary.elements.any { it.contains("Unsafe link") || it.contains("Data link") })
    }

    @Test
    fun extractsTextareaAndSelectMetadataWithoutUserValuesOrOptionText() {
        val html = """
            <label for="message">Message</label>
            <textarea id="message" name="message" placeholder="Write a reply">private draft text <h1>Fake textarea heading</h1></textarea>
            <label for="country">Country</label>
            <select id="country" name="country"><option>India</option><option>Japan</option></select>
            <label for="bank">Bank account number</label>
            <select id="bank" name="bank"><option>123456789</option></select>
            <textarea name="otp_code">987654</textarea>
        """.trimIndent()

        val summary = ComputerUseAndCodingEngine.extractDomAccessibilityElements(html)

        assertTrue(summary.elements.any { it.startsWith("[TEXTAREA]") && it.contains("Label: Message") })
        assertTrue(summary.elements.any { it.startsWith("[SELECT]") && it.contains("Label: Country") })
        assertFalse(summary.elements.any { it.contains("private draft text") })
        assertFalse(summary.elements.any { it.contains("Fake textarea heading") })
        assertFalse(summary.elements.any { it.contains("India") || it.contains("Japan") })
        assertFalse(summary.elements.any { it.contains("Bank account") || it.contains("123456789") })
        assertFalse(summary.elements.any { it.contains("987654") || it.contains("otp_code") })
    }

    @Test
    fun unclosedTextareaFailsClosedAndDoesNotExposeRemainder() {
        val html = """
            <h1>Visible introduction</h1>
            <textarea name="message">private text
            <h2>Must not be extracted</h2>
            <button>Must not be extracted either</button>
        """.trimIndent()

        val summary = ComputerUseAndCodingEngine.extractDomAccessibilityElements(html)

        assertTrue(summary.elements.any { it == "[H1] Visible introduction" })
        assertFalse(summary.elements.any { it.contains("Must not be extracted") })
    }

    @Test
    fun clampsRequestedElementCountAndHandlesNegativeLimits() {
        val html = """
            <h1>One</h1><h2>Two</h2><h3>Three</h3>
            <button>Four</button><button>Five</button>
            <a href="/six">Six</a><input name="seven" />
        """.trimIndent()

        assertEquals(0, ComputerUseAndCodingEngine.extractDomAccessibilityElements(html, 0).elements.size)
        assertEquals(0, ComputerUseAndCodingEngine.extractDomAccessibilityElements(html, -10).elements.size)
        assertEquals(2, ComputerUseAndCodingEngine.extractDomAccessibilityElements(html, 2).elements.size)
        assertTrue(ComputerUseAndCodingEngine.extractDomAccessibilityElements(html, Int.MAX_VALUE).elements.size <= 60)
    }

    @Test
    fun boundsDirectHtmlInputAndReportsTruncation() {
        val oversized = "x".repeat(180_001)
        val summary = ComputerUseAndCodingEngine.extractDomAccessibilityElements(oversized)

        assertEquals("Untitled Page", summary.title)
        assertTrue(summary.summaryText.contains("HTML input truncated at 180000 characters"))
        assertTrue(summary.elements.isEmpty())
    }

    @Test
    fun nestedHiddenAncestorsDoNotLeakNestedControlsOrFollowingContent() {
        val html = """
            <div hidden>
              <div>
                <div>
                  <button>Hidden deep action</button>
                  <a href="/hidden">Hidden deep link</a>
                </div>
              </div>
            </div>
            <section aria-hidden="true">
              <section>
                <h2>Nested hidden heading</h2>
              </section>
            </section>
            <div style="visibility:hidden">
              <div><input name="hidden_contact" /></div>
            </div>
            <h1>Visible after hidden regions</h1>
            <button>Visible action</button>
        """.trimIndent()

        val summary = ComputerUseAndCodingEngine.extractDomAccessibilityElements(html)

        assertTrue(summary.elements.any { it == "[H1] Visible after hidden regions" })
        assertTrue(summary.elements.any { it == "[BUTTON] Visible action" })
        assertFalse(summary.elements.any { it.contains("Hidden deep") })
        assertFalse(summary.elements.any { it.contains("Nested hidden") })
        assertFalse(summary.elements.any { it.contains("hidden_contact") })
    }

    @Test
    fun incompleteHtmlCommentFailsClosedForTheRemainingSource() {
        val html = """
            <h1>Visible before comment</h1>
            <!-- comment is never closed
            <h2>Must not be extracted</h2>
            <button>Must not be extracted either</button>
        """.trimIndent()

        val summary = ComputerUseAndCodingEngine.extractDomAccessibilityElements(html)

        assertTrue(summary.elements.any { it == "[H1] Visible before comment" })
        assertFalse(summary.elements.any { it.contains("Must not be extracted") })
    }

    @Test
    fun extractedLinksDropQueriesFragmentsAndCredentialBearingUrls() {
        val html = """
            <a href="/reset?token=secret-value#confirm">Reset link</a>
            <a href="https://example.org/profile?session=hidden#top">Profile</a>
            <a href="//example.net/path?auth=hidden">External protocol-relative</a>
            <a href="https://user:password@example.com/private">Credential link</a>
            <a href="mailto:person@example.org">Email link</a>
            <a href="java&#x73;cript:alert(1)">Encoded active link</a>
        """.trimIndent()

        val summary = ComputerUseAndCodingEngine.extractDomAccessibilityElements(html)
        val links = summary.elements.filter { it.startsWith("[LINK]") }.joinToString("\n")

        assertTrue(links.contains("[LINK] Reset link → /reset"))
        assertTrue(links.contains("[LINK] Profile → https://example.org/profile"))
        assertTrue(links.contains("[LINK] External protocol-relative → https://example.net/path"))
        assertFalse(links.contains("secret-value"))
        assertFalse(links.contains("session=hidden"))
        assertFalse(links.contains("auth=hidden"))
        assertFalse(links.contains("user:password"))
        assertFalse(links.contains("Email link"))
        assertFalse(links.contains("Encoded active link"))
    }

    @Test
    fun malformedUnclosedHiddenAncestorFailsClosedForRemainderOfDocument() {
        val html = """
            <h1>Visible introduction</h1>
            <section aria-hidden="true">
              <div>
                <button>Must remain hidden</button>
            <h2>Should not leak after malformed section</h2>
            <button>Also hidden because ancestor never closed</button>
        """.trimIndent()

        val summary = ComputerUseAndCodingEngine.extractDomAccessibilityElements(html)

        assertTrue(summary.elements.any { it == "[H1] Visible introduction" })
        assertFalse(summary.elements.any { it.contains("Must remain hidden") })
        assertFalse(summary.elements.any { it.contains("Should not leak") })
        assertFalse(summary.elements.any { it.contains("Also hidden") })
    }

    @Test
    fun decodesCommonAndNumericEntitiesWithoutDoubleDecoding() {
        val html = """
            <title>Tea &amp; Coffee</title>
            <h1>Symbols: &quot;quote&quot; &#39;apostrophe&#39; &#x1F680; &amp;lt;</h1>
            <button aria-label="Go &amp; continue"></button>
        """.trimIndent()

        val summary = ComputerUseAndCodingEngine.extractDomAccessibilityElements(html)

        assertEquals("Tea & Coffee", summary.title)
        assertTrue(summary.elements.any { it == "[H1] Symbols: \"quote\" 'apostrophe' 🚀 &lt;" })
        assertTrue(summary.elements.any { it == "[BUTTON] Go & continue" })
    }
}
