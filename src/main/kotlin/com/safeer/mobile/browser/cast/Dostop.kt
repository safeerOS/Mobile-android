package com.safeer.mobile.browser.cast

import android.content.Context
import android.util.Log
import com.safeer.mobile.browser.cast.DostopPravila.Zahteva
import com.safeer.mobile.browser.cast.DostopPravila.Zmoznost

/**
 * Kaj sme vsaka druga naprava v Safeer Linku na TEM telefonu (pravila: [DostopPravila], ista kot na TV in racunalniku -
 * core/link_dostop.py). Zapis je samo na tej napravi: o svojih vsebinah odloca vsaka naprava sama, nic iz dohodnega
 * sporocila ne da dostopa.
 *
 * Tedenski pregled 4. 11. 2026: telefon je izvedel vsak control.command katerekoli naprave v Linku (aplikacije,
 * datoteke, ponovni zagon, odpiranje strani), ker preverbe ni imel. Zdaj: naprava brez zapisa nima dostopa; ob prvem
 * zagonu po uvedbi obdrzijo dostop naprave, ki so bile s telefonom v krogu ze pred [MEJA_TELEFONA] (uporabnikove
 * dosedanje naprave delajo naprej brez dotika), pozneje dodane zacnejo brez. Odpre jih uporabnik na strani Safeer Link.
 *
 * Tedenski pregled 9. 12. 2026 (V2): zapis dovoljenj bere in pise SAMO [DostopShramba] (kot na TV). Prej je imel ta
 * objekt svoj predpomnilnik istega zapisa: odvzet dostop je Hub (ozjiKrog iz DostopShramba) se uporabljal, umik druge
 * naprave pa je zapisal star zemljevid in odvzeti dostop vrnil.
 *
 * Telefon zascite od naprave do naprave (E2e) se nima: odloca oznaka posiljatelja, ki jo vpise sredisce (enako kot
 * TV za napravo, ki zascite se ne zna).
 */
object Dostop {
    private const val TAG = "SafeerDostop"
    private const val PREFS = DostopShramba.PREFS
    private const val KLJUC_PODEDOVANO = "podedovano_ob"
    /**
     * Neodvisni pregled 4. 11. 2026 09:10: kljuci clanov kroga, kot jih je ta naprava hranila ob prvem zagonu procesa z
     * dovoljenji - zapise jih [zapomniZnane] iz Application.onCreate, preden Link sprejme karkoli. Cas »dodano« v krogu
     * nastavi druga naprava, zato sam ne odloca o podedovanem dostopu. DostopShramba ga prebere ob prvem nalaganju.
     */
    private const val KLJUC_ZNANI = "znani_ob_uvedbi"
    /** Krog te naprave na disku (KrogNaprave: safeer_cast_prefs / KrogZaupanja.KLJUC_SHRAMBE). */
    private const val PREFS_KROGA = "safeer_cast_prefs"

    /** 4. 11. 2026 00:00:00 UTC - uvedba dovoljenj na telefonu (TV: DostopPravila.MEJA_PODEDOVANJA, 6. 10. 2026). */
    const val MEJA_TELEFONA = 1_793_750_400.0

    init {
        // Pred prvim nalaganjem zapisa (Application.onCreate -> zapomniZnane je prvi dotik tega objekta).
        DostopShramba.mejaPodedovanja = MEJA_TELEFONA
        DostopShramba.znaniObvezni = true     // brez zapisa znanih kljucev ne podeduje nihce (kot pred V2)
    }

    /**
     * Enkrat, ob prvem zagonu z dovoljenji (Application.onCreate - pred vsako storitvijo in sporocilom Linka): kljuci, ki
     * jih je ta naprava ze imela v krogu. Bere krog z diska v svoj primerek (ne v skupni KrogNaprave), commit = zapis takoj.
     */
    @android.annotation.SuppressLint("ApplySharedPref")  // namerno commit: zapis mora biti na disku pred Linkom
    fun zapomniZnane(ctx: Context) {
        try {
            val prefs = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.contains(KLJUC_PODEDOVANO) || prefs.contains(KLJUC_ZNANI)) return
            val json = ctx.applicationContext.getSharedPreferences(PREFS_KROGA, Context.MODE_PRIVATE).getString(KrogZaupanja.KLJUC_SHRAMBE, null)
            val kljuci = if (json.isNullOrBlank()) emptySet()
                else KrogZaupanja().apply { zdruzi(json, obvesti = false) }.clani().map { it.kljuc }.toSet()
            prefs.edit().putStringSet(KLJUC_ZNANI, kljuci).commit()
        } catch (e: Throwable) { Log.w(TAG, "znani kljuci ob uvedbi: ${e.javaClass.simpleName}") }
    }

    /** Stalna oznaka naprave (jedro); prazna, ce je pod oznako v krogu drug kljuc - taka oznaka nima nicesar. */
    fun jedro(ctx: Context, id: String): String = DostopShramba.jedro(ctx, id)

    fun jeTaNaprava(ctx: Context, id: String): Boolean = DostopShramba.jeTaNaprava(ctx, id)

    // Ukazi telefona: brez porocitve polnega dostopa (kot pred V2); porocitev velja samo za ozji krog v HubKrmilnik.
    fun zmoznosti(ctx: Context, id: String): Set<Zmoznost> = DostopShramba.zmoznosti(ctx, id, porocitev = false)

    private fun clanKroga(ctx: Context, jedro: String): Boolean {
        val krog = try { KrogNaprave.krog(ctx) } catch (_: Throwable) { return false }
        val jedra = HashSet<String>()
        try {
            for (cl in krog.clani()) { jedra.add(cl.id); try { jedra.add(KrogZaupanja.idIzKljuca(cl.kljuc)) } catch (_: Throwable) { } }
        } catch (_: Throwable) { return false }
        val nas = DostopShramba.lastnoJedro(ctx)
        return DostopPravila.clanKroga(jedro, { it == nas }, { it in jedra }, { krog.jeUmaknjen(it) })
    }

    /** Ali sme [posiljatelj] izvesti ukaz [dejanje] (control.command). Zavrnitev gre v dnevnik brez vsebine ukaza. */
    fun smeDejanje(ctx: Context, posiljatelj: String, dejanje: String): Boolean {
        val zahteva = DostopPravila.zahtevaDejanja(dejanje)
        val sme = DostopPravila.smeUkaz(dejanje, DostopPravila.sme(zmoznosti(ctx, posiljatelj), zahteva)) {
            clanKroga(ctx, jedro(ctx, posiljatelj))
        }
        if (!sme) Log.i(TAG, "Zavrnjeno: ${posiljatelj.ifBlank { "(neznan posiljatelj)" }} nima dostopa za $dejanje ($zahteva)")
        return sme
    }

    /** Kot [smeDejanje] za sporocila, ki niso ukaz (stran, ki se odpre sama, zaslon, usklajevanje). */
    fun smeSporocilo(ctx: Context, posiljatelj: String, tip: String, dejanje: String = ""): Boolean {
        val zahteva = DostopPravila.zahtevaSporocila(tip, dejanje)
        val sme = DostopPravila.sme(zmoznosti(ctx, posiljatelj), zahteva)
        if (!sme) Log.i(TAG, "Zavrnjeno: ${posiljatelj.ifBlank { "(neznan posiljatelj)" }} nima dostopa za $tip ($zahteva)")
        return sme
    }

    /** Ali je napravi [id] odprt ozji krog (vse). Za stikalo na strani Safeer Link. */
    fun vOzjemKrogu(ctx: Context, id: String): Boolean = DostopPravila.sme(zmoznosti(ctx, id), Zahteva.VSE)

    /**
     * Uporabnik je na TEM telefonu (stran Safeer Link, most v locenem pogledu brez spletnih strani) napravi [id] odprl ali
     * zaprl ozji krog. Prazen nabor = brez dostopa (naprava samo pomaga pri povezavi). Ozji krog vkljucuje vse zmoznosti
     * (lastnik 25. 10. 2026 10:49: ena privolitev, brez locenih stikal). Zapis je v [DostopShramba] (en sam predpomnilnik).
     */
    fun nastavi(ctx: Context, id: String, dano: Set<Zmoznost>) {
        val (j, novo) = DostopShramba.nastavi(ctx, id, dano) ?: return
        if (Zmoznost.DATOTEKE !in novo) {
            try { com.safeer.mobile.browser.link.DatotekeStreznik.preklici(id); com.safeer.mobile.browser.link.DatotekeStreznik.preklici(j) } catch (_: Throwable) { }
        }
    }
}
