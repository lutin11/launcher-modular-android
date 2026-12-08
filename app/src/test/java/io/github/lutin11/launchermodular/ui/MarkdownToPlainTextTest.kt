package io.github.lutin11.launchermodular.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests the Markdown to plain text conversion used for the one-line preview
 * of a note in the Notes page.
 *
 * Each case feeds a small Markdown document and expects the markup to be
 * removed while the words stay in order: the preview shows a whole note on a
 * single line, so syntax characters must not leak into it and line breaks must
 * become spaces.
 */
class MarkdownToPlainTextTest {

    @Test
    fun `headings and block quotes lose their markers`() {
        assertEquals("Title", markdownToPlainText("# Title"))
        assertEquals("Title", markdownToPlainText("###### Title"))
        assertEquals("Quoted", markdownToPlainText("> Quoted"))
    }

    @Test
    fun `list markers are removed and items stay in order`() {
        assertEquals("one two", markdownToPlainText("- one\n- two"))
        assertEquals("one two", markdownToPlainText("* one\n* two"))
        assertEquals("first second", markdownToPlainText("1. first\n2. second"))
    }

    @Test
    fun `inline markup is removed`() {
        assertEquals("bold", markdownToPlainText("**bold**"))
        assertEquals("italic", markdownToPlainText("*italic*"))
        assertEquals("code", markdownToPlainText("`code`"))
        assertEquals("a and b", markdownToPlainText("*a* and *b*"))
    }

    @Test
    fun `links keep their text and drop the url`() {
        assertEquals("Documentation", markdownToPlainText("[Documentation](https://example.com)"))
    }

    @Test
    fun `a whole note becomes one trimmed line`() {
        val note = """
            # Shopping

            Buy **milk** and:
            - bread
            - cheese

            See the [list](https://example.com).
        """.trimIndent()
        assertEquals(
            "Shopping Buy milk and: bread cheese See the list.",
            markdownToPlainText(note)
        )
    }
}
