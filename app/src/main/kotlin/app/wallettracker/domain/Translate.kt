package app.wallettracker.domain

import java.text.Normalizer

/**
 * Offline translator for category and sub-category names, Italian <-> English (the app's languages).
 * No internet and no outside service: a built-in dictionary of money/shopping words, plus the word-order
 * rules short labels need ("Biglietti di club" -> "Club tickets", "Riparazioni urgenti" -> "Urgent repairs").
 * Names it doesn't know (brands, places: Uber, Lidl, Spotify) stay as typed. The result is always shown
 * to the user, who can correct it.
 */
object Translate {

    const val IT = "it"
    const val EN = "en"
    val languages = listOf(IT, EN)

    // ---------------------------------------------------------------- dictionary

    /** Whole labels translated as a unit (checked first, both directions). */
    private val phrases = listOf(
        "cibo in viaggio" to "food while travelling",
        "supermercato in viaggio" to "groceries while travelling",
        "regali di viaggio" to "travel gifts",
        "drink in club/eventi" to "drinks in clubs/events",
        "drink nei club" to "drinks in clubs",
        "bevande nei club" to "drinks in clubs",
        "biglietti di club / eventi" to "club / event tickets",
        "biglietti club / eventi" to "club / event tickets",
        "club / eventi" to "clubs / events",
        "ticket luoghi/attrazioni" to "sights / attractions tickets",
        "biglietti luoghi/attrazioni" to "sights / attractions tickets",
        "spese mediche urgenti" to "urgent medical costs",
        "riparazioni urgenti" to "urgent repairs",
        "retta sportiva" to "sports fees",
        "rette sportive" to "sports fees",
        "serate dj" to "dj gigs",
        "fast food" to "fast food",
        "mangiare fuori" to "eating out",
        "trasporto pubblico" to "public transport",
        "commissioni bancarie" to "bank fees",
        "spese bancarie" to "bank charges",
        "conto corrente" to "current account",
        "carta di credito" to "credit card",
        "buoni pasto" to "meal vouchers",
        "cura personale" to "personal care",
        "istruzione e cultura" to "education & culture",
        "inviati ad altri" to "sent to others",
        "altre entrate" to "other income",
        "lavoro extra" to "side work",
        "animali domestici" to "pets",
        "attrezzatura dj" to "dj gear",
        "abbonamenti streaming" to "streaming subscriptions",
        "uscite serali" to "nights out",
        "vita notturna" to "nightlife",
        "colazione fuori" to "breakfast out",
        "pranzo fuori" to "lunch out",
        "cena fuori" to "dinner out",
        "taglio di capelli" to "haircut",
        "noleggio auto" to "car rental",
        "assicurazione auto" to "car insurance",
        "bollo auto" to "car tax",
        "spesa alimentare" to "groceries",
        "in viaggio" to "while travelling",
    )

    /** Single words: Italian -> English. Plural forms listed separately. */
    private val words = """
        abbonamento=subscription abbonamenti=subscriptions acqua=water affitto=rent alloggio=accommodation alloggi=accommodation
        alimentari=groceries amici=friends amico=friend animali=animals animale=animal assicurazione=insurance assicurazioni=insurance
        attività=activities attrazione=attraction attrazioni=attractions attrezzatura=gear auto=car automobile=car autobus=bus
        bagaglio=luggage bambini=children bambino=child banca=bank bancomat=atm bar=bar barbiere=barber benzina=petrol bevanda=drink
        bevande=drinks biglietto=ticket biglietti=tickets bici=bike bicicletta=bicycle birra=beer birre=beers bollette=bills bolletta=bill
        caffè=coffee caffe=coffee cancelleria=stationery capelli=hair carburante=fuel carta=card casa=home cena=dinner cene=dinners
        cibo=food cinema=cinema club=club cocktail=cocktails colazione=breakfast commissione=fee commissioni=fees compleanno=birthday
        compleanni=birthdays concerto=concert concerti=concerts condominio=building_fees conto=account corso=course corsi=courses
        cosmetici=cosmetics cucina=kitchen cultura=culture dentista=dentist discoteca=nightclub discoteche=nightclubs dischi=records
        disco=record divertimento=fun dj=dj donazione=donation donazioni=donations elettricità=electricity elettronica=electronics
        entrate=income entrata=income evento=event eventi=events famiglia=family farmacia=pharmacy farmaci=medicines festa=party
        feste=parties fiori=flowers fitness=fitness formazione=training freelance=freelance frutta=fruit gas=gas gelato=ice_cream
        gelati=ice_creams giardino=garden giochi=games gioco=game giocattoli=toys gioielli=jewellery hobby=hobbies hotel=hotel
        imprevisti=unexpected imprevisto=unexpected interessi=interest internet=internet investimenti=investments investimento=investment
        istruzione=education lavanderia=laundry lavoro=work libri=books libro=book luce=electricity luoghi=sights luogo=place mance=tips
        mancia=tip manutenzione=maintenance mare=sea medicine=medicines medico=doctor mercato=market metro=metro metropolitana=metro
        mobili=furniture moto=motorbike multa=fine multe=fines musica=music museo=museum musei=museums noleggio=rental occhiali=glasses
        ospedale=hospital pagamento=payment pagamenti=payments palestra=gym pane=bread panetteria=bakery parcheggio=parking
        parrucchiere=hairdresser passaggi=rides passaggio=ride pasticceria=pastry_shop pedaggi=tolls pedaggio=toll pensione=pension
        pizza=pizza pizzeria=pizzeria pranzo=lunch pranzi=lunches prestito=loan prestiti=loans produzioni=productions produzione=production
        profumi=perfumes regali=gifts regalo=gift riparazione=repair riparazioni=repairs ristorante=restaurant ristoranti=restaurants
        rifiuti=waste rimborso=refund rimborsi=refunds risparmi=savings risparmio=savings salute=health scarpe=shoes scuola=school
        serata=night serate=nights servizi=services sigarette=cigarettes software=software spesa=shopping spese=expenses sport=sport
        stipendio=salary streaming=streaming strumenti=instruments supermercato=supermarket tabacchi=tobacco taxi=taxi tasse=taxes
        tassa=tax teatro=theatre telefono=phone traghetto=ferry trasporti=transport trasporto=transport treno=train treni=trains
        trucco=make-up uber=uber università=university uscite=outings vacanza=holiday vacanze=holidays varie=miscellaneous vendite=sales
        vendita=sale verdura=vegetables vestiti=clothes viaggio=travel viaggi=travel vino=wine vini=wines visita=visit visite=visits
        voli=flights volo=flight accessori=accessories animali=pets cane=dog gatto=cat veterinario=vet ottico=optician
        """.trimIndent().split(Regex("\\s+")).filter { "=" in it }
        .associate { it.substringBefore("=") to it.substringAfter("=").replace('_', ' ') } // "_" = a space inside an English value

    /** English adjectives that go after the noun in Italian, with their Italian form (plural, the usual label form). */
    private val adjectives = mapOf(
        "urgent" to "urgenti", "medical" to "mediche", "personal" to "personali", "public" to "pubblici", "monthly" to "mensili",
        "online" to "online", "extra" to "extra", "local" to "locali", "international" to "internazionali", "small" to "piccole",
        "big" to "grandi", "new" to "nuovi", "used" to "usati", "digital" to "digitali", "sports" to "sportive", "bank" to "bancarie",
    )

    private val itConnectors = mapOf("e" to "and", "di" to "of", "del" to "of", "della" to "of", "dei" to "of", "degli" to "of", "delle" to "of",
        "per" to "for", "con" to "with", "al" to "at", "alla" to "at", "nel" to "in", "nei" to "in", "nella" to "in", "in" to "in", "a" to "to")
    private val enConnectors = mapOf("and" to "e", "&" to "e", "of" to "di", "for" to "per", "with" to "con", "at" to "al", "in" to "in", "to" to "a", "the" to "")

    private val enToIt: Map<String, String> by lazy {
        val out = HashMap<String, String>()
        words.forEach { (it, en) -> out.putIfAbsent(en, it) }
        out
    }

    // ---------------------------------------------------------------- language detection

    private val enWords: Set<String> by lazy { words.values.flatMap { tokens(it) }.toSet() + adjectives.keys }

    private fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    private fun tokens(s: String) = Regex("[\\p{L}\\p{N}'-]+").findAll(s.lowercase()).map { it.value }.toList()

    /** "it", "en", or null when it can't tell (e.g. only brand names, or words used in both languages). */
    fun detect(text: String): String? {
        val toks = tokens(text)
        if (toks.isEmpty()) return null
        var it = 0.0
        var en = 0.0

        for (t in toks) {
            val inIt = words.containsKey(t) || itConnectors.containsKey(t) && t != "in" && t != "a"
            val inEn = t in enWords || enConnectors.containsKey(t) && t != "in"
            if (inIt && !inEn) it += 1.0
            if (inEn && !inIt) en += 1.0
            // Endings and letters typical of each language.
            if (Regex(".*(zione|zioni|ità|ria|rie|ieri|etti|ette|ini|ane|oni)$").matches(t) || Regex(".*[àèéìòù].*").matches(t)) it += 0.5
            if (Regex(".*(tion|tions|ing|ness|ment|ments|ship|ies|ful)$").matches(t) || "th" in t || "w" in t || t.endsWith("y")) en += 0.5
        }
        return when {
            it > en -> IT
            en > it -> EN
            else -> null
        }
    }

    // ---------------------------------------------------------------- translation

    /** Translates a short label from [from] to [to]; unknown words stay as typed. */
    fun translate(text: String, from: String, to: String): String {
        val src = text.trim()
        if (src.isEmpty() || from == to) return src
        val key = plain(src).replace(Regex("\\s+"), " ")
        phrases.firstOrNull { (i, e) -> plain(if (from == IT) i else e) == key }?.let { (i, e) ->
            return styleLike(src, if (to == IT) i else e)
        }
        // Parts separated by " / ", "·", "," or "&" are translated one by one.
        val sep = Regex("\\s*([/·,+]|&)\\s*")
        if (sep.containsMatchIn(src)) {
            val parts = src.split(sep)
            val glue = sep.findAll(src).map { it.value.trim() }.toList()
            val out = StringBuilder()
            parts.forEachIndexed { i, p ->
                out.append(translate(p, from, to))
                if (i < glue.size) out.append(if (glue[i] == "/" || glue[i] == "·") " ${glue[i]} " else "${if (glue[i] == "&" && to == IT) " e" else glue[i]} ")
            }
            return styleLike(src, out.toString().replace(Regex("\\s+"), " ").trim())
        }
        val toks = src.split(Regex("\\s+"))
        val lower = toks.map { plain(it) }
        val result: List<String> = if (from == IT) itToEn(toks, lower) else enToItList(toks, lower)
        return styleLike(src, result.filter { it.isNotBlank() }.joinToString(" "))
    }

    private fun word(t: String, raw: String, dict: Map<String, String>): String =
        dict[t] ?: dict.entries.firstOrNull { plain(it.key) == t }?.value ?: raw

    private fun itToEn(raw: List<String>, t: List<String>): List<String> {
        // "N1 di N2" -> "N2 N1" (biglietti di club -> club tickets)
        if (t.size == 3 && t[1] in setOf("di", "da") && (words.containsKey(t[0]) || words.containsKey(t[2]))) {
            return listOf(word(t[2], raw[2], words), word(t[0], raw[0], words))
        }
        // "noun adjective" -> "adjective noun" (riparazioni urgenti -> urgent repairs)
        if (t.size == 2) {
            val adj = adjectives.entries.firstOrNull { plain(it.value) == t[1] }?.key
            if (adj != null) return listOf(adj, word(t[0], raw[0], words))
        }
        return t.mapIndexed { i, w -> itConnectors[w] ?: word(w, raw[i], words) }
    }

    private fun enToItList(raw: List<String>, t: List<String>): List<String> {
        // "adjective noun" -> "noun adjective" (urgent repairs -> riparazioni urgenti)
        if (t.size == 2 && adjectives.containsKey(t[0])) return listOf(word(t[1], raw[1], enToIt), adjectives.getValue(t[0]))
        // "noun noun" -> "noun2 di noun1" (club tickets -> biglietti di club)
        if (t.size == 2 && enToIt.containsKey(t[1])) return listOf(word(t[1], raw[1], enToIt), "di", word(t[0], raw[0], enToIt))
        return t.mapIndexed { i, w -> enConnectors[w] ?: word(w, raw[i], enToIt) }
    }

    /** Same capital-letter style as what the user typed: "Title Case", "UPPER" or sentence case. Brands keep their case. */
    private fun styleLike(source: String, out: String): String {
        val words = source.split(Regex("\\s+")).filter { it.any(Char::isLetter) }
        val title = words.size > 1 && words.all { it.first().isUpperCase() }
        val upper = source.any(Char::isLetter) && source == source.uppercase()
        return when {
            upper -> out.uppercase()
            title -> out.split(" ").joinToString(" ") { w -> if (w.length > 2 || w == w.uppercase()) w.replaceFirstChar { it.titlecase() } else w }
            else -> out.replaceFirstChar { it.titlecase() }
        }
    }

    /**
     * Names in every app language for something the user typed: the language it was typed in is
     * recognised (falling back to the app's language), the other one is translated.
     */
    fun namesFor(typed: String, appLanguage: String, typedLanguage: String? = null): Map<String, String> {
        val from = typedLanguage ?: detect(typed) ?: appLanguage
        return languages.associateWith { lang -> if (lang == from) typed.trim() else translate(typed, from, lang) }
    }
}
