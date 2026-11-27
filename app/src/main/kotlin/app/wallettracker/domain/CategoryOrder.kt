package app.wallettracker.domain

import app.wallettracker.data.CategorySort

/** Orders categories / sub-categories the way the user chose: most used, A→Z, Z→A, newest, oldest. */
object CategoryOrder {
    fun <T> sort(list: List<T>, mode: CategorySort, name: (T) -> String, id: (T) -> Long, uses: (T) -> Int): List<T> {
        val byName = compareBy<T> { Suggest.plain(name(it)) }
        return when (mode) {
            CategorySort.MOST_USED -> list.sortedWith(compareByDescending<T> { uses(it) }.then(byName))
            CategorySort.AZ -> list.sortedWith(byName)
            CategorySort.ZA -> list.sortedWith(byName.reversed())
            CategorySort.NEWEST -> list.sortedByDescending(id)
            CategorySort.OLDEST -> list.sortedBy(id)
        }
    }
}
