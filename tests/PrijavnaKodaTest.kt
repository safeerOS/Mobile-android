package com.safeer.mobile.browser.link

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/** Koda, ki jo telefon pokaze ob seznanitvi: povezava QR kot na racunalniku in slika, ki jo bralnik res prebere. */
fun main() {
    val odtis = "ab".repeat(32)
    val povezava = PrijavnaKoda.povezava("q1", "00ff", odtis.uppercase(), "192.168.0.87:8990")
    check(povezava == "https://safeer.si/p#i=q1&s=00ff&f=$odtis&a=192.168.0.87:8990") { "NAPAKA povezava: $povezava" }
    check(PrijavnaKoda.sha256("123456") == "8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92") { "NAPAKA sha256" }
    repeat(200) { check(PrijavnaKoda.sestMestna().matches(Regex("\\d{6}"))) { "NAPAKA 6 mest" } }

    // SVG narisemo nazaj v tocke in preberemo z bralnikom QR.
    val svg = PrijavnaKoda.svg(povezava)
    val n = Regex("viewBox=\"0 0 (\\d+) ").find(svg)!!.groupValues[1].toInt()
    val m = 4
    val tocke = IntArray(n * m * n * m) { -1 }
    for (g in Regex("M(\\d+) (\\d+)h1v1h-1z").findAll(svg)) {
        val (x, y) = g.destructured
        for (dy in 0 until m) for (dx in 0 until m)
            tocke[(y.toInt() * m + dy) * n * m + x.toInt() * m + dx] = 0xFF000000.toInt()
    }
    val prebrano = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(n * m, n * m, tocke)))).text
    check(prebrano == povezava) { "NAPAKA QR: $prebrano" }
    // Brez enega sredisca: trenutno najprej, brez podvojenih; za vtipkano kodo tisto, ki ravno kaze kodo.
    val vsa = PrijavnaKoda.sredisca("wss://a/cast/ws", listOf("wss://b/cast/ws", "wss://a/cast/ws", "", "wss://c/cast/ws"))
    check(vsa == listOf("wss://a/cast/ws", "wss://b/cast/ws", "wss://c/cast/ws")) { "NAPAKA sredisca: $vsa" }
    check(PrijavnaKoda.izberi(vsa) { it.contains("//c/") } == "wss://c/cast/ws") { "NAPAKA izbira odprtega" }
    check(PrijavnaKoda.izberi(vsa) { true } == "wss://a/cast/ws") { "NAPAKA trenutno ima prednost" }
    check(PrijavnaKoda.izberi(vsa) { false } == "wss://a/cast/ws") { "NAPAKA brez odprtega ostane trenutno" }
    // QR sprejme le naprava, ki je na istem srediscu: kaze izvoljeno (prioriteta, nato id), ne prvega najdenega.
    fun hub(id: String, prio: Int) = com.safeer.mobile.browser.cast.IzvolitevHuba.Kandidat(id, prio, "wss://$id/cast/ws")
    val zaQr = PrijavnaKoda.zaQr(listOf(hub("telefon", 20), hub("pc-b", 80), hub("pc-a", 80)), "wss://staro/cast/ws")
    check(zaQr == listOf("pc-a", "pc-b", "telefon", "staro").map { "wss://$it/cast/ws" }) { "NAPAKA za QR: $zaQr" }
    println("PrijavnaKodaTest: OK")
}
