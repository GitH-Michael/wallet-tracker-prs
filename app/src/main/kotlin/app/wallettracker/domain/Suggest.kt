package app.wallettracker.domain

import app.wallettracker.data.AppData
import app.wallettracker.data.TxKind

/**
 * Category suggestions learned from the user's own history: while a note is typed,
 * past entries with a similar note propose their category (and account).
 * Runs entirely on the phone; no AI, no internet.
 */
object Suggest {

    data class Hit(val note: String, val categoryId: Long, val accountId: Long?, val score: Double, val subcategoryId: Long? = null)

    /** Lower case without accents, so "citta" finds "Città". */
    fun plain(s: String): String =
        java.text.Normalizer.normalize(s.trim().lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /**
     * Places used before that match what's being typed. Patient on purpose (the user's choice): nothing
     * until at least [minChars] letters are typed (the screen also waits for a short pause). Places used
     * with the same sub-category / category come first, then the most used and most recent.
     */
    fun places(data: AppData, typed: String, categoryId: Long?, subcategoryId: Long?, limit: Int = 4, minChars: Int = 3): List<String> {
        val q = plain(typed)
        // Counted as typed, spaces included ("Mc " is 3), but never on spaces alone.
        if (typed.trimStart().length < minChars || q.isEmpty()) return emptyList()
        class Acc(val name: String, var score: Double)
        val acc = LinkedHashMap<String, Acc>()
        data.transactions.asSequence().filter { it.place.isNotBlank() }.take(3000).forEachIndexed { index, t ->
            val key = plain(t.place)
            val match = when {
                key.startsWith(q) -> 3.0
                key.split(Regex("[\\s,.\\-/]+")).any { it.startsWith(q) } -> 2.0
                key.contains(q) -> 1.0
                else -> return@forEachIndexed
            }
            val context = when {
                subcategoryId != null && t.subcategoryId == subcategoryId -> 3.0
                categoryId != null && t.categoryId == categoryId -> 2.0
                else -> 1.0
            }
            // Newest entries come first in the list: the spelling used most recently is kept.
            val a = acc.getOrPut(key) { Acc(t.place.trim(), 0.0) }
            a.score += match * context / (1.0 + index / 100.0)
        }
        return acc.filterKeys { it != q } // already typed in full: nothing to suggest
            .values.sortedByDescending { it.score }.take(limit).map { it.name }
    }

    fun forNote(data: AppData, kind: TxKind, typed: String, limit: Int = 3): List<Hit> {
        val q = typed.trim().lowercase()
        if (q.length < 2 || kind == TxKind.TRANSFER) return emptyList()
        val words = q.split(Regex("\\s+")).filter { it.length >= 3 }

        data class Acc(var note: String, val categoryId: Long, val subcategoryId: Long?, var accountId: Long?, var score: Double)
        val acc = LinkedHashMap<Triple<String, Long, Long?>, Acc>()

        data.transactions.asSequence()
            .filter { it.kind == kind && it.categoryId != null && it.note.isNotBlank() && data.categoryById[it.categoryId]?.archived == false }
            .take(2000)
            .forEachIndexed { index, t ->
                val n = t.note.trim().lowercase()
                val base = when {
                    n == q -> 10.0
                    n.startsWith(q) -> 6.0
                    n.contains(q) -> 3.0
                    words.isNotEmpty() && words.any { w -> n.split(Regex("\\s+")).any { it.startsWith(w) } } -> 2.0
                    else -> 0.0
                }
                if (base == 0.0) return@forEachIndexed
                // Recent entries count more.
                val score = base / (1.0 + index / 50.0)
                // The sub-category is suggested too, if it still exists.
                val sub = t.subcategoryId?.takeIf { data.subcategoryById.containsKey(it) }
                val key = Triple(n, t.categoryId!!, sub)
                val a = acc.getOrPut(key) { Acc(t.note.trim(), t.categoryId, sub, t.accountId ?: t.splits.firstOrNull()?.accountId, 0.0) }
                a.score += score
            }
        return acc.values
            .sortedByDescending { it.score }
            .distinctBy { Triple(it.categoryId, it.subcategoryId, it.note.lowercase()) }
            .take(limit)
            .map { Hit(it.note, it.categoryId, it.accountId, it.score, it.subcategoryId) }
    }
}
