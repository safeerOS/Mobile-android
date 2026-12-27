package com.safeer.mobile.browser

import android.app.Application
import com.safeer.mobile.browser.cast.Dostop
import com.safeer.mobile.browser.cast.DostopShramba
import com.safeer.mobile.browser.cast.KrogNaprave
import com.safeer.mobile.browser.link.DeljenjeZaslonaStoritev
import com.safeer.mobile.browser.link.LinkVarnostPravila

/**
 * Neodvisni pregled 4. 11. 2026 09:10: prvo, kar tece v procesu (pred vsako dejavnostjo, storitvijo in sporocilom Linka).
 * Dostop si tu zapomni, katere naprave so bile v krogu te naprave pred uvedbo dovoljenj - podedovan dostop potem ne
 * sloni na casu, ki ga v krog vpise druga naprava.
 */
class SafeerAplikacija : Application() {
    override fun onCreate() {
        super.onCreate()
        // Naprava, umaknjena iz kroga, ne sme vec gledati zaslona tega telefona (kot na TV in racunalniku).
        KrogNaprave.obUmikuNaprav("zaslon") { ctx, umaknjeni ->
            val cilj = DeljenjeZaslonaStoritev.cilj
            if (LinkVarnostPravila.koncajDeljenje(DeljenjeZaslonaStoritev.tece || DeljenjeZaslonaStoritev.zaganja, cilj, DostopShramba.jedro(ctx, cilj), umaknjeni))
                DeljenjeZaslonaStoritev.ustavi(ctx)
        }
        Dostop.zapomniZnane(this)
    }
}
