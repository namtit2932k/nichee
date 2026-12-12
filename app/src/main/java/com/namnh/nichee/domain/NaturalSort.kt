package com.namnh.nichee.domain

/**
 * Case-insensitive natural sort comparator: compares embedded digit runs numerically
 * ("Track 2" < "Track 10", "2022 - A" < "2023 - B") without allocating regex matches per step.
 */
object NaturalSort : Comparator<String> {

    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        val lenA = a.length
        val lenB = b.length

        while (i < lenA && j < lenB) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val startA = i
                while (i < lenA && a[i].isDigit()) i++
                val startB = j
                while (j < lenB && b[j].isDigit()) j++

                val numCmp = compareNumericRuns(a, startA, i, b, startB, j)
                if (numCmp != 0) return numCmp
            } else {
                val lowerA = ca.lowercaseChar()
                val lowerB = cb.lowercaseChar()
                if (lowerA != lowerB) return lowerA.compareTo(lowerB)
                i++
                j++
            }
        }
        return (lenA - i).compareTo(lenB - j)
    }

    private fun compareNumericRuns(
        a: String,
        startA: Int,
        endA: Int,
        b: String,
        startB: Int,
        endB: Int,
    ): Int {
        var idxA = startA
        while (idxA < endA && a[idxA] == '0') idxA++
        var idxB = startB
        while (idxB < endB && b[idxB] == '0') idxB++

        val sigLenA = endA - idxA
        val sigLenB = endB - idxB
        if (sigLenA != sigLenB) return sigLenA.compareTo(sigLenB)

        for (k in 0 until sigLenA) {
            val diff = a[idxA + k].compareTo(b[idxB + k])
            if (diff != 0) return diff
        }
        // Tie-break equal numeric values by shorter leading zeros first ("1" < "01")
        return (endA - startA).compareTo(endB - startB)
    }
}
