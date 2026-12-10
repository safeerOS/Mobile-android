package com.safeer.mobile.browser.link

import com.safeer.mobile.browser.cast.HubUsmerjevalnik
import com.safeer.mobile.browser.cast.Spake2

/**
 * Naprava, ki pokaze 6-mestno kodo, proti ENEMU srediscu (SPAKE2). Koda ne gre po omrezju, niti zgoscena:
 * sredisce mora najprej dokazati, da jo pozna ([odgovor]), sele nato naprava dokaze isto in verjame zetonu.
 * [odtis] je potrdilo iz zive povezave TLS, zato posrednik s svojim potrdilom ne more preposlati izziva.
 */
class IzzivKode(koda: String, idNaprave: String, odtis: String) {
    private val spake = Spake2.odjemalec(koda, idNaprave, HubUsmerjevalnik.IDENTITETA_HUBA,
        odtis.toByteArray(), idNaprave.toByteArray())
    /** Prvo sporocilo (hex) za /cast/pair/qr/start. */
    val pb: String = Spake2.hex(spake.sporocilo())
    var preverjeno = false
        private set
    /** Razlicni izzivi, na katerih sredisce kode ni poznalo (ugibanje). */
    var neuspeli = 0
        private set
    private var zadnji = ""

    /** cB (hex) za naslednji /cast/pair/qr/status, ce je [pa] nov in [ca] dokazuje kodo; sicer null. */
    fun odgovor(pa: String, ca: String): String? {
        if (pa.isEmpty() || pa == zadnji) return null
        zadnji = pa
        val cb = try {
            val cb = spake.zakljuci(Spake2.hex(pa))
            if (spake.preveri(Spake2.hex(ca))) cb else null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (cb == null) {
            neuspeli++
            return null
        }
        preverjeno = true
        return Spake2.hex(cb)
    }
}
