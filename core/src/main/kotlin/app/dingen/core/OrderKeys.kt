package app.dingen.core

/**
 * Order keys (protocol.md section 5): a port of the npm package
 * `fractional-indexing` 4.0.0 with its default base-62 alphabet, plus the
 * rules for placing items in a row.
 */
object OrderKeys {
    private const val DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    private const val ZERO = '0'
    private val SMALLEST_INTEGER = "A" + "0".repeat(26)

    class InvalidKeyException(message: String) : IllegalArgumentException(message)

    private fun midpoint(a: String, b: String?): String {
        if (b != null && a >= b) throw InvalidKeyException("$a >= $b")
        if (a.endsWith(ZERO) || (b != null && b.endsWith(ZERO))) throw InvalidKeyException("trailing zero")
        if (b != null) {
            var n = 0
            while (n < b.length && (a.getOrNull(n) ?: ZERO) == b[n]) n++
            if (n > 0) return b.substring(0, n) + midpoint(a.drop(n), b.substring(n).ifEmpty { null })
        }
        val digitA = if (a.isNotEmpty()) digitValue(a[0]) else 0
        val digitB = if (b != null) digitValue(b[0]) else DIGITS.length
        return if (digitB - digitA > 1) {
            // Round half up, as Math.round does in the reference package.
            val mid = Math.floor(0.5 * (digitA + digitB) + 0.5).toInt()
            DIGITS[mid].toString()
        } else if (b != null && b.length > 1) {
            b.substring(0, 1)
        } else {
            DIGITS[digitA] + midpoint(a.drop(1), null)
        }
    }

    private fun digitValue(c: Char): Int {
        val index = DIGITS.indexOf(c)
        if (index < 0) throw InvalidKeyException("invalid digit: $c")
        return index
    }

    private fun integerLength(head: Char): Int = when (head) {
        in 'a'..'z' -> head - 'a' + 2
        in 'A'..'Z' -> 'Z' - head + 2
        else -> throw InvalidKeyException("invalid order key head: $head")
    }

    private fun integerPart(key: String): String {
        if (key.isEmpty()) throw InvalidKeyException("empty order key")
        val length = integerLength(key[0])
        if (length > key.length) throw InvalidKeyException("invalid order key: $key")
        return key.substring(0, length)
    }

    private fun validate(key: String) {
        if (key == SMALLEST_INTEGER) throw InvalidKeyException("invalid order key: $key")
        val integer = integerPart(key)
        val fraction = key.substring(integer.length)
        if (fraction.endsWith(ZERO)) throw InvalidKeyException("invalid order key: $key")
        for (c in key.substring(1)) digitValue(c)
    }

    private fun increment(x: String): String? {
        val head = x[0]
        val digs = x.substring(1).toCharArray()
        var carry = true
        var i = digs.size - 1
        while (carry && i >= 0) {
            val d = digitValue(digs[i]) + 1
            if (d == DIGITS.length) {
                digs[i] = ZERO
            } else {
                digs[i] = DIGITS[d]
                carry = false
            }
            i--
        }
        if (!carry) return head + String(digs)
        if (head == 'Z') return "a$ZERO"
        if (head == 'z') return null
        val h = head + 1
        return if (h > 'a') h + String(digs) + ZERO else h + String(digs).dropLast(1)
    }

    private fun decrement(x: String): String? {
        val head = x[0]
        val digs = x.substring(1).toCharArray()
        val last = DIGITS.last()
        var borrow = true
        var i = digs.size - 1
        while (borrow && i >= 0) {
            val d = digitValue(digs[i]) - 1
            if (d == -1) {
                digs[i] = last
            } else {
                digs[i] = DIGITS[d]
                borrow = false
            }
            i--
        }
        if (!borrow) return head + String(digs)
        if (head == 'a') return "Z$last"
        if (head == 'A') return null
        val h = head - 1
        return if (h < 'Z') h + String(digs) + last else h + String(digs).dropLast(1)
    }

    /** A key that sorts between [a] and [b]; null means "no neighbour on that side". */
    fun between(a: String?, b: String?): String {
        var lower = a
        var upper = b
        if (lower != null) validate(lower)
        if (upper != null) validate(upper)
        if (lower != null && upper != null) {
            if (lower == upper) throw InvalidKeyException("$lower == $upper")
            if (lower > upper) {
                val swap = lower
                lower = upper
                upper = swap
            }
        }
        if (lower == null) {
            if (upper == null) return "a$ZERO"
            val ib = integerPart(upper)
            val fb = upper.substring(ib.length)
            if (ib == SMALLEST_INTEGER) return ib + midpoint("", fb)
            if (ib < upper) return ib
            return decrement(ib) ?: throw InvalidKeyException("cannot decrement any more")
        }
        if (upper == null) {
            val ia = integerPart(lower)
            val fa = lower.substring(ia.length)
            return increment(ia) ?: (ia + midpoint(fa, null))
        }
        val ia = integerPart(lower)
        val fa = lower.substring(ia.length)
        val ib = integerPart(upper)
        val fb = upper.substring(ib.length)
        if (ia == ib) return ia + midpoint(fa, fb)
        val i = increment(ia) ?: throw InvalidKeyException("cannot increment any more")
        return if (i < upper) i else ia + midpoint(fa, null)
    }

    /** [n] keys between [a] and [b], in order. */
    fun nBetween(a: String?, b: String?, n: Int): List<String> {
        if (n <= 0) return emptyList()
        if (n == 1) return listOf(between(a, b))
        if (b == null) {
            var c = between(a, null)
            val result = mutableListOf(c)
            repeat(n - 1) {
                c = between(c, null)
                result.add(c)
            }
            return result
        }
        if (a == null) {
            var c = between(null, b)
            val result = mutableListOf(c)
            repeat(n - 1) {
                c = between(null, c)
                result.add(c)
            }
            result.reverse()
            return result
        }
        val mid = n / 2
        val c = between(a, b)
        return nBetween(a, c, mid) + c + nBetween(c, b, n - mid - 1)
    }

    data class Sibling(val id: String, val order: String)

    data class Placement(val orders: List<String>, val renumber: Map<String, String>)

    /**
     * Where [count] items land at [index] in [siblings] (sorted, without the
     * moved items). When no key fits between the neighbours the whole row is
     * renumbered; [Placement.renumber] then lists the siblings whose key
     * changes (protocol.md 5.3).
     */
    fun place(siblings: List<Sibling>, index: Int, count: Int): Placement {
        val at = index.coerceIn(0, siblings.size)
        val before = siblings.getOrNull(at - 1)?.order
        val after = siblings.getOrNull(at)?.order
        if (before == null || after == null || before < after) {
            try {
                return Placement(nBetween(before, after, count), emptyMap())
            } catch (_: InvalidKeyException) {
                // A neighbour carries a key that is not a valid fractional
                // index (older data, another client). Fall through and
                // renumber the row, which always works.
            }
        }
        val fresh = nBetween(null, null, siblings.size + count)
        val renumber = LinkedHashMap<String, String>()
        siblings.forEachIndexed { i, sibling ->
            val key = if (i < at) fresh[i] else fresh[i + count]
            if (key != sibling.order) renumber[sibling.id] = key
        }
        return Placement(fresh.subList(at, at + count).toList(), renumber)
    }

    /** The key for an item appended after [last] (the highest key in the row, or null). */
    fun after(last: String?): String =
        try {
            between(last, null)
        } catch (_: InvalidKeyException) {
            // The last key is not a valid fractional index; a longer string
            // with the same prefix still sorts after it.
            last + "V"
        }

    /** Sorts by order, then by id, both by code unit. */
    fun <T> sorted(items: Iterable<T>, order: (T) -> String, id: (T) -> String): List<T> =
        items.sortedWith { x, y ->
            val byOrder = order(x).compareTo(order(y))
            if (byOrder != 0) byOrder else id(x).compareTo(id(y))
        }
}
