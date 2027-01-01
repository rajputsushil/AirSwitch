package com.airswitch.app.commands

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

object MathEvaluator {

    private const val DIVIDE_BY_ZERO_MESSAGE = "Cannot divide by zero"

    private val LEADING_FILLER_REGEX = Regex(
        """^(?:what\s+is|what's|whats|how\s+much\s+is|calculate|compute|tell\s+me)\s+"""
    )
    private val TRAILING_NOISE_REGEX = Regex("""(?:\s+equals|\?|\.)+$""")
    private val NUMBER_COMMA_REGEX = Regex("""(?<=\d),(?=\d)""")

    private val PERCENT_OF_REGEX = Regex(
        """^(-?\d+(?:\.\d+)?)\s*(?:%|percent)\s+of\s+(-?\d+(?:\.\d+)?)$"""
    )
    private val PREFIX_ADD_REGEX = Regex(
        """^add\s+(-?\d+(?:\.\d+)?)\s+(?:and|to|\+)\s+(-?\d+(?:\.\d+)?)$"""
    )
    private val PREFIX_SUBTRACT_REGEX = Regex(
        """^subtract\s+(-?\d+(?:\.\d+)?)\s+from\s+(-?\d+(?:\.\d+)?)$"""
    )

    private val MULTIPLIED_BY_REGEX = Regex("""\bmultiplied\s+by\b""")
    private val DIVIDED_BY_REGEX = Regex("""\bdivided\s+by\b""")
    private val ADD_WORD_REGEX = Regex("""\b(?:plus|add)\b""")
    private val SUB_WORD_REGEX = Regex("""\b(?:minus|subtract)\b""")
    private val MUL_WORD_REGEX = Regex("""\b(?:times|into|x)\b""")
    private val DIV_WORD_REGEX = Regex("""\bover\b""")

    private val ALLOWED_EXPR_REGEX = Regex("""^[\d\s+\-*/().]+$""")
    private val HAS_BINARY_OP_REGEX = Regex("""\d\s*[+\-*/]|\)\s*[+\-*/]""")

    private class DivideByZeroException : RuntimeException()

    fun evaluate(spoken: String): String? {
        val cleaned = preprocess(spoken)
        if (cleaned.isEmpty()) return null

        PERCENT_OF_REGEX.matchEntire(cleaned)?.let { match ->
            val percent = match.groupValues[1].toDoubleOrNull() ?: return null
            val base = match.groupValues[2].toDoubleOrNull() ?: return null
            return formatResult((percent / 100.0) * base)
        }

        PREFIX_ADD_REGEX.matchEntire(cleaned)?.let { match ->
            val a = match.groupValues[1].toDoubleOrNull() ?: return null
            val b = match.groupValues[2].toDoubleOrNull() ?: return null
            return formatResult(a + b)
        }

        PREFIX_SUBTRACT_REGEX.matchEntire(cleaned)?.let { match ->
            val subtrahend = match.groupValues[1].toDoubleOrNull() ?: return null
            val minuend = match.groupValues[2].toDoubleOrNull() ?: return null
            return formatResult(minuend - subtrahend)
        }

        val normalized = normalizeOperators(cleaned)
        if (!ALLOWED_EXPR_REGEX.matches(normalized) || !HAS_BINARY_OP_REGEX.containsMatchIn(normalized)) {
            return null
        }

        return try {
            val result = ExpressionParser(normalized).parse() ?: return null
            if (!result.isFinite()) return null
            formatResult(result)
        } catch (_: DivideByZeroException) {
            DIVIDE_BY_ZERO_MESSAGE
        }
    }

    private fun preprocess(input: String): String {
        return input
            .trim()
            .lowercase(Locale.ROOT)
            .replace(NUMBER_COMMA_REGEX, "")
            .replace(LEADING_FILLER_REGEX, "")
            .replace(TRAILING_NOISE_REGEX, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun normalizeOperators(input: String): String {
        return input
            .replace(MULTIPLIED_BY_REGEX, "*")
            .replace(DIVIDED_BY_REGEX, "/")
            .replace(ADD_WORD_REGEX, "+")
            .replace(SUB_WORD_REGEX, "-")
            .replace(MUL_WORD_REGEX, "*")
            .replace(DIV_WORD_REGEX, "/")
    }

    private fun formatResult(value: Double): String {
        val safeValue = if (value == 0.0) 0.0 else value
        val scaled = BigDecimal.valueOf(safeValue)
            .setScale(2, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return if (scaled.compareTo(BigDecimal.ZERO) == 0) "0" else scaled.toPlainString()
    }

    private class ExpressionParser(private val expr: String) {
        private var pos = 0

        fun parse(): Double? {
            val value = parseExpression() ?: return null
            skipWhitespace()
            return if (pos == expr.length) value else null
        }

        private fun parseExpression(): Double? {
            var left = parseTerm() ?: return null
            while (true) {
                skipWhitespace()
                when {
                    consume('+') -> {
                        val right = parseTerm() ?: return null
                        left += right
                    }
                    consume('-') -> {
                        val right = parseTerm() ?: return null
                        left -= right
                    }
                    else -> return left
                }
            }
        }

        private fun parseTerm(): Double? {
            var left = parseFactor() ?: return null
            while (true) {
                skipWhitespace()
                when {
                    consume('*') -> {
                        val right = parseFactor() ?: return null
                        left *= right
                    }
                    consume('/') -> {
                        val right = parseFactor() ?: return null
                        if (right == 0.0) throw DivideByZeroException()
                        left /= right
                    }
                    else -> return left
                }
            }
        }

        private fun parseFactor(): Double? {
            skipWhitespace()
            if (consume('+')) return parseFactor()
            if (consume('-')) {
                val factor = parseFactor() ?: return null
                return -factor
            }
            if (consume('(')) {
                val inner = parseExpression() ?: return null
                skipWhitespace()
                if (!consume(')')) return null
                return inner
            }
            return parseNumber()
        }

        private fun parseNumber(): Double? {
            skipWhitespace()
            val start = pos
            var hasDigit = false
            var hasDot = false

            while (pos < expr.length) {
                val c = expr[pos]
                when {
                    c in '0'..'9' -> {
                        hasDigit = true
                        pos++
                    }
                    c == '.' && !hasDot -> {
                        hasDot = true
                        pos++
                    }
                    else -> break
                }
            }

            if (!hasDigit) return null
            return expr.substring(start, pos).toDoubleOrNull()
        }

        private fun consume(expected: Char): Boolean {
            if (pos < expr.length && expr[pos] == expected) {
                pos++
                return true
            }
            return false
        }

        private fun skipWhitespace() {
            while (pos < expr.length && expr[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
