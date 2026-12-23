package com.example.core.translation.eval

/**
 * Real offline evaluation metrics for translation quality benchmarking.
 *
 * Implements character n-gram F-score (**chrF**, Popović 2015, default β = 2, n = 1..6)
 * without fabricating scores. Neural metrics such as COMET require an external neural
 * evaluator model and are intentionally not approximated on-device.
 */
object TranslationMetrics {

    fun chrF(
        hypothesis: String,
        reference: String,
        charOrder: Int = 6,
        beta: Double = 2.0,
        ignoreWhitespace: Boolean = true
    ): Double {
        val hyp = if (ignoreWhitespace) hypothesis.filterNot { it.isWhitespace() } else hypothesis.trim()
        val ref = if (ignoreWhitespace) reference.filterNot { it.isWhitespace() } else reference.trim()

        if (hyp.isEmpty() && ref.isEmpty()) return 1.0
        if (hyp.isEmpty() || ref.isEmpty()) return 0.0

        val effectiveOrder = minOf(charOrder, maxOf(hyp.length, ref.length))
        var avgPrecision = 0.0
        var avgRecall = 0.0
        var countedOrders = 0

        for (n in 1..effectiveOrder) {
            val hypNgrams = extractCharNgrams(hyp, n)
            val refNgrams = extractCharNgrams(ref, n)
            if (hypNgrams.isEmpty() || refNgrams.isEmpty()) continue

            var overlap = 0
            for ((gram, hypCount) in hypNgrams) {
                overlap += minOf(hypCount, refNgrams[gram] ?: 0)
            }
            val totalHyp = hypNgrams.values.sum()
            val totalRef = refNgrams.values.sum()

            avgPrecision += overlap.toDouble() / totalHyp.toDouble()
            avgRecall += overlap.toDouble() / totalRef.toDouble()
            countedOrders++
        }

        if (countedOrders == 0) return 0.0
        avgPrecision /= countedOrders
        avgRecall /= countedOrders

        val betaSq = beta * beta
        val denom = (betaSq * avgPrecision) + avgRecall
        return if (denom == 0.0) 0.0 else ((1.0 + betaSq) * avgPrecision * avgRecall) / denom
    }

    private fun extractCharNgrams(text: String, n: Int): Map<String, Int> {
        if (text.length < n) return emptyMap()
        val map = HashMap<String, Int>()
        for (i in 0..(text.length - n)) {
            val gram = text.substring(i, i + n)
            map[gram] = (map[gram] ?: 0) + 1
        }
        return map
    }
}
