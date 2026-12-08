package io.github.lutin11.launchermodular.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Tests the arithmetic evaluator behind the Home search bar: operator
 * precedence and associativity, decimal separators, and the cases that must
 * not be treated as a calculation.
 *
 * Inputs are given exactly as the search bar would show them, including the
 * typographic operators (× ÷) and the French decimal comma, because the
 * evaluator normalises them before parsing. [Calculator.evaluate] returns
 * null when the text is not an operation or cannot be evaluated;
 * [Calculator.format] is the display form shown next to the query.
 */
class CalculatorTest {

    @Test
    fun `operators keep their precedence`() {
        assertEquals(14.0, Calculator.evaluate("2+3*4"))
        assertEquals(10.0, Calculator.evaluate("2*3+4"))
        // A left-to-right reading would give 3.5 here.
        assertEquals(5.0, Calculator.evaluate("3+4/2"))
        assertEquals(1.0, Calculator.evaluate("(2+3)/(2+3)"))
    }

    @Test
    fun `powers are right associative and divisions left associative`() {
        // 2^(3^2), not (2^3)^2: the parser recurses on the exponent.
        assertEquals(512.0, Calculator.evaluate("2^3^2"))
        // 20/4/5, not 20/(4/5).
        assertEquals(1.0, Calculator.evaluate("20/4/5"))
    }

    @Test
    fun `signs apply before a power`() {
        // Known limitation of the grammar: the unary sign binds to the base,
        // so -3^2 is (-3)^2, not -(3^2).
        assertEquals(9.0, Calculator.evaluate("-3^2"))
        assertEquals(-6.0, Calculator.evaluate("2*-3"))
        assertEquals(1.0, Calculator.evaluate("-2+3"))
        // Unary signs chain: "+-5" is -(+5), then +2 makes -3.
        assertEquals(-3.0, Calculator.evaluate("+-5+2"))
    }

    @Test
    fun `modulo and division by zero`() {
        assertEquals(1.0, Calculator.evaluate("7%3"))
        assertNull(Calculator.evaluate("7/0"))
        assertNull(Calculator.evaluate("7%0"))
    }

    @Test
    fun `commas, typographic operators and spaces are accepted`() {
        assertEquals(3.5, Calculator.evaluate("1,5+2"))
        assertEquals(42.0, Calculator.evaluate("6×7"))
        assertEquals(1.5, Calculator.evaluate("6÷4"))
        assertEquals(5.0, Calculator.evaluate(" 2 + 3 "))
    }

    @Test
    fun `a lone number is not a calculation`() {
        // The search bar must not answer "5" while the user types a word or a
        // contact name that starts with digits.
        assertNull(Calculator.evaluate("5"))
        assertNull(Calculator.evaluate("-5"))
        assertNull(Calculator.evaluate("5)"))
        assertEquals(10.0, Calculator.evaluate("5+5"))
    }

    @Test
    fun `text that is not an expression is refused`() {
        assertNull(Calculator.evaluate(""))
        assertNull(Calculator.evaluate("   "))
        assertNull(Calculator.evaluate("abc"))
        assertNull(Calculator.evaluate("1e3+1"))
        assertNull(Calculator.evaluate("2(3+4)"))
        assertNull(Calculator.evaluate("1..2+1"))
    }

    @Test
    fun `unbalanced parentheses are refused`() {
        assertNull(Calculator.evaluate("(1+2"))
        assertNull(Calculator.evaluate("()"))
        assertEquals(14.0, Calculator.evaluate("2*(3+4)"))
    }

    @Test
    fun `a result too large for a double is refused`() {
        // 9^387420489 overflows to infinity, which must never be shown.
        assertNull(Calculator.evaluate("9^9^9"))
    }

    @Test
    fun `format prints integers without decimals and rounds to six digits`() {
        assertEquals("14", Calculator.format(14.0))
        assertEquals("3.5", Calculator.format(3.5))
        assertEquals("-0.125", Calculator.format(-0.125))
        assertEquals("1.414214", Calculator.format(Math.sqrt(2.0)))
        assertEquals("0.333333", Calculator.format(1.0 / 3.0))
    }

    @Test
    fun `format never uses scientific notation`() {
        // %.6f keeps a long but readable number instead of "1.0E20".
        assertEquals("100000000000000000000", Calculator.format(1.0e20))
    }
}
