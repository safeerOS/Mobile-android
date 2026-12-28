package com.safeer.mobile.browser.link

import android.content.Context
import android.util.Log
import com.safeer.mobile.browser.cast.HubKrmilnik
import com.safeer.mobile.browser.cast.HubPairing
import com.safeer.mobile.browser.cast.KrogNaprave
import com.safeer.mobile.browser.cast.HubTls
import com.safeer.mobile.browser.cast.Seznanitve
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * »Pokazi mojo kodo«: ta telefon se prijavi srediscu (/cast/pair/qr/start), pokaze QR in 6 mest in caka, da ga dovoli
 * naprava, ki je ze v Safeer Linku. Koda po omrezju ne gre; sredisce jo mora dokazati ([IzzivKode]). Ni v Link Core.
 */
object LastnaKoda {
    private const val TAG = "SafeerLastnaKoda"
    private const val NAJVEC_NEUSPELIH = 20
    @Volatile private var seja = 0

    private class Prijava(val osnova: String, val odtis: String, val telo: JSONObject, val skrivnost: String,
                          val qrId: String, val velja: Long, val odjemalec: OkHttpClient, val izziv: IzzivKode)

    @Volatile private var odprte: List<Prijava> = emptyList()
    /** Dovoljena prijava, ki caka na potrditev na tem telefonu. */
    @Volatile private var shrani: (() -> Unit)? = null

    /** Zaporedna stevilka; [prekini] jo poveca, zato se z njo pozna preklic med iskanjem sredisc. */
    fun stanje(): Int = seja

    /** Opusti kodo in to pove srediscem, da prijave ne visijo do poteka. */
    @Synchronized
    fun prekini() {
        seja++
        shrani = null
        val stare = odprte
        odprte = emptyList()
        if (stare.isNotEmpty()) Thread { preklici(stare) }.start()
    }

    private fun preklici(prijave: List<Prijava>) {
        for (p in prijave) try {
            post(p.odjemalec, "${p.osnova}/cast/pair/qr/cancel", p.telo)
        } catch (e: Exception) {
            Log.i(TAG, "Preklica kode ni bilo mogoce sporociti: ${e.javaClass.simpleName}")
        }
    }

    /** Uporabnik je na telefonu odgovoril na »Povežem?«. True, ce je seznanitev shranjena. */
    fun potrdi(da: Boolean): Boolean {
        val s = shrani
        shrani = null
        if (!da || s == null) return false
        s()
        return true
    }

    /**
     * Ista 6-mestna koda se prijavi na VSA sredisca v omrezju, da jo lahko vpise katerakoli naprava v Linku. QR kaze na
     * prvo. [dovoljena] dobi (naslov, kratek odtis); seznanitev se shrani sele po potrdi(true). Klici na delovni niti.
     */
    fun zacni(context: Context, sredisca: List<String>, idNaprave: String, ime: String,
              pokazi: (String, String) -> Unit, dovoljena: (String, String) -> Unit, konec: (String) -> Unit) {
        val app = context.applicationContext
        prekini()
        val moja = seja
        Thread({
            try {
                val koda = PrijavnaKoda.sestMestna()
                val prijave = sredisca.mapNotNull { prijavi(app, it, idNaprave, ime, koda) }
                if (prijave.isEmpty()) { if (moja == seja) konec("povezava_ni_uspela"); return@Thread }
                val velja = synchronized(this) { (moja == seja).also { if (it) odprte = prijave } }
                if (!velja) { preklici(prijave); return@Thread }
                val prva = prijave.first()
                pokazi(koda, PrijavnaKoda.svg(PrijavnaKoda.povezava(prva.qrId, prva.skrivnost, prva.odtis, prva.osnova.removePrefix("https://"))))
                val rok = android.os.SystemClock.elapsedRealtime() + prijave.maxOf { it.velja }.coerceIn(60, 300) * 1000
                val konecCakanja = AtomicBoolean()
                fun tece() = moja == seja && !konecCakanja.get() && android.os.SystemClock.elapsedRealtime() < rok
                // Vsako sredisce svoja nit: clanov vpis kode caka le 5 s, nedosegljivo sredisce ga ne sme zamuditi.
                val niti = prijave.map { p ->
                    Thread({
                        while (tece()) {
                            try {
                                Thread.sleep(2000)
                                var (st, s) = post(p.odjemalec, "${p.osnova}/cast/pair/qr/status", p.telo)
                                val cb = p.izziv.odgovor(s.optString("pake_pa"), s.optString("pake_ca"))
                                // Prevec ugibanj kode: to sredisce opustimo. Steje se po srediscu, da lazno ne podre pravih.
                                if (p.izziv.neuspeli >= NAJVEC_NEUSPELIH) {
                                    preklici(listOf(p))
                                    return@Thread
                                }
                                if (cb != null) {
                                    val dokaz = JSONObject(p.telo.toString()).put("pake_cb", cb)
                                    post(p.odjemalec, "${p.osnova}/cast/pair/qr/status", dokaz).let { st = it.first; s = it.second }
                                }
                                val zeton = s.optString("token")
                                if (st != 200 || !s.optBoolean("approved") || zeton.isEmpty()) continue
                                // Lazno sredisce lahko sporoci »odobreno«: verjamemo le z dokazom kode ali skrivnosti iz QR.
                                if (!p.izziv.zaupaZetonu(s.optString("qr_dokaz"), p.skrivnost)) continue
                                if (moja != seja || !konecCakanja.compareAndSet(false, true)) return@Thread
                                sprejmi(app, moja, p, zeton, prijave, dovoljena)
                            } catch (_: java.io.IOException) {
                                continue
                            } catch (e: Exception) {
                                Log.w(TAG, "Sredisce med cakanjem: ${e.javaClass.simpleName}")
                                return@Thread
                            }
                        }
                    }, "safeer-lastna-koda-hub").apply { isDaemon = true; start() }
                }
                niti.forEach { it.join() }
                if (moja == seja && !konecCakanja.get()) konec("qr_potekla")
            } catch (e: Exception) {
                Log.w(TAG, "Lastna koda ni uspela: ${e.javaClass.simpleName}")
                if (moja == seja) konec("povezava_ni_uspela")
            }
        }, "safeer-lastna-koda").apply { isDaemon = true }.start()
    }

    private fun sprejmi(app: Context, moja: Int, p: Prijava, zeton: String, prijave: List<Prijava>, dovoljena: (String, String) -> Unit) {
        val naslov = p.osnova.removePrefix("https://")
        val oznaka = KrogNaprave.oznakaOdjave(app)
        val zapis = {
            // Isti zapis kot HubPairing (control_token, odtis, seznam seznanitev); po odjavi nic.
            KrogNaprave.zapisiPovezavo(app, oznaka) {
                    putString(HubPairing.KEY_CONTROL_TOKEN, zeton).putString(HubTls.KEY_HUB_FP, p.odtis)
                    putString("hub_url", "wss://$naslov/cast/ws").putString("hub_ticket_path", "/cast/ticket")
                    Seznanitve.zapomni(app, p.odtis, zeton, "wss://$naslov/cast/ws")
                }
        }
        synchronized(this) {
            if (moja != seja) return
            shrani = zapis
            odprte = emptyList()
        }
        preklici(prijave - p)
        dovoljena(naslov, p.odtis.take(16).chunked(4).joinToString(" "))
    }

    private fun prijavi(app: Context, naslovHuba: String, idNaprave: String, ime: String, koda: String): Prijava? = try {
        val osnova = HubPairing.httpBase(naslovHuba)
        val skrivnost = PrijavnaKoda.skrivnost(16)
        val prevzem = PrijavnaKoda.skrivnost(24)
        // Prva zahteva sprejme potrdilo in si ga zapomni (izziv kode je vezan nanj); vse naslednje so pripete.
        val (g, zaupnik) = HubTls.okhttp(graditelj(), null)
        if (osnova.startsWith("https://")) post(g.build(), "$osnova/cast/pair/qr/odprto", JSONObject())
        val odtis = zaupnik.videni.orEmpty().lowercase()
        if (odtis.isEmpty()) null else {
            val odjemalec = HubTls.okhttp(graditelj(), odtis).first.build()
            val izziv = IzzivKode(koda, idNaprave, odtis)
            val (status, o) = post(odjemalec, "$osnova/cast/pair/qr/start", JSONObject()
                .put("device_id", idNaprave).put("name", ime).put("platform", HubKrmilnik.platforma(app))
                .put("secret_sha256", PrijavnaKoda.sha256(skrivnost)).put("poll_secret", prevzem)
                .put("pake_pb", izziv.pb))
            val qrId = o.optString("qr_id")
            if (status != 200 || qrId.isEmpty()) null else Prijava(osnova, odtis,
                JSONObject().put("qr_id", qrId).put("device_id", idNaprave).put("poll_secret", prevzem),
                skrivnost, qrId, o.optLong("expires_in_seconds", 300), odjemalec, izziv)
        }
    } catch (e: Exception) {
        Log.i(TAG, "Sredisce ni sprejelo prijave: ${e.javaClass.simpleName}")
        null
    }

    private fun graditelj() = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false)

    private fun post(odjemalec: OkHttpClient, url: String, telo: JSONObject): Pair<Int, JSONObject> {
        val zahteva = Request.Builder().url(url)
            .post(telo.toString().toRequestBody("application/json".toMediaTypeOrNull())).build()
        odjemalec.newCall(zahteva).execute().use { r ->
            return r.code to (try { JSONObject(r.body?.string().orEmpty()) } catch (_: Exception) { JSONObject() })
        }
    }
}
