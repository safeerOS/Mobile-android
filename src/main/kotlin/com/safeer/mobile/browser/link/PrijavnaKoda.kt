package com.safeer.mobile.browser.link

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.safeer.mobile.browser.cast.IzvolitevHuba
import com.google.zxing.qrcode.encoder.Encoder
import java.security.MessageDigest
import java.security.SecureRandom

/** Koda, ki jo telefon pokaze ob seznanitvi (QR in 6 mest) - cisto, brez Androida (tests/PrijavnaKodaTest.kt). */
object PrijavnaKoda {
    private val nakljucje = SecureRandom()

    /** Ista oblika kot na racunalniku (core/link_hub.py, QR_POVEZAVA); bere jo QrPrijavaActivity. */
    fun povezava(qrId: String, skrivnost: String, odtis: String, naslov: String): String =
        "https://safeer.si/p#i=$qrId&s=$skrivnost&f=${odtis.lowercase()}&a=$naslov"

    fun sestMestna(): String = "%06d".format(nakljucje.nextInt(1_000_000))

    fun skrivnost(bajtov: Int): String = hex(ByteArray(bajtov).also { nakljucje.nextBytes(it) })

    fun sha256(niz: String): String = hex(MessageDigest.getInstance("SHA-256").digest(niz.toByteArray(Charsets.UTF_8)))

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    /** Vsa sredisca, ki jih velja poskusiti: trenutno najprej, brez praznih in podvojenih, najvec 6. */
    fun sredisca(trenutno: String, najdena: List<String>): List<String> =
        (listOf(trenutno) + najdena).filter { it.isNotBlank() }.distinct().take(6)

    /**
     * Sredisca za lastno kodo: QR kaze na prvo, napravo pa sprejme le nekdo, ki je na istem srediscu - zato izvoljeno
     * naprej (isti vrstni red kot [IzvolitevHuba]), shranjeni naslov zadnji.
     */
    fun zaQr(najdena: List<IzvolitevHuba.Kandidat>, trenutno: String): List<String> =
        (najdena.sortedWith { a, b -> if (IzvolitevHuba.jePred(a, b)) -1 else if (IzvolitevHuba.jePred(b, a)) 1 else 0 }
            .map { it.naslov } + trenutno).filter { it.isNotBlank() }.distinct().take(6)

    /** Za vtipkano kodo: prvo sredisce, ki ravno kaze kodo; ce ga ni, ostane prvo (trenutno). */
    fun izberi(sredisca: List<String>, kazeKodo: (String) -> Boolean): String =
        sredisca.firstOrNull(kazeKodo) ?: sredisca.firstOrNull().orEmpty()

    /** QR kot SVG (crni kvadratki na beli podlagi, 4 kvadratki roba). */
    fun svg(besedilo: String): String {
        val m = Encoder.encode(besedilo, ErrorCorrectionLevel.M).matrix
        val n = m.width + 8
        val pot = StringBuilder()
        for (y in 0 until m.height) for (x in 0 until m.width)
            if (m.get(x, y).toInt() == 1) pot.append('M').append(x + 4).append(' ').append(y + 4).append("h1v1h-1z")
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $n $n\" shape-rendering=\"crispEdges\">" +
            "<rect width=\"$n\" height=\"$n\" fill=\"#fff\"/><path fill=\"#000\" d=\"$pot\"/></svg>"
    }
}
