package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.ui.homeTour
import app.wallettracker.ui.screens.guideSections
import app.wallettracker.ui.screens.searchGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The guide: every topic has its texts, and the search finds the right topic for what people type. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "it")
class GuideTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun first(q: String) = searchGuide(q) { ctx.getString(it) }.firstOrNull()?.id

    @Test
    fun everyTopicHasTextAndAUniqueId() {
        val topics = guideSections.flatMap { it.topics }
        assertEquals(topics.size, topics.map { it.id }.toSet().size)
        topics.forEach { t ->
            assertTrue(t.id, ctx.getString(t.title).isNotBlank())
            assertTrue(t.id, ctx.getString(t.body).length > 80)
        }
        app.wallettracker.ui.Tours.all.values.flatten().forEach { assertTrue(ctx.getString(it.title).isNotBlank() && ctx.getString(it.text).isNotBlank()) }
        assertEquals(setOf("home", "entries", "charts", "trips", "settings"), app.wallettracker.ui.Tours.all.keys)
    }

    @Test
    fun searchFindsTheRightTopic() {
        assertEquals("add_entry", first("come aggiungo una spesa"))
        assertEquals("split_people", first("voglio dividere il conto con gli amici"))
        assertEquals("backup", first("backup"))
        assertEquals("lock", first("pin"))
        assertEquals("import", first("importare estratto conto"))
        assertEquals("transfer", first("prelievo bancomat"))
        assertEquals("trips", first("viaggio"))
        assertEquals("map", first("mappa delle spese"))
        assertEquals("split_bill", first("pagamento in più categorie"))
        assertEquals("settle", first("credito saldato"))
        assertEquals("place", first("città del negozio"))
        assertTrue(searchGuide("zzzz") { ctx.getString(it) }.isEmpty())
    }
}
