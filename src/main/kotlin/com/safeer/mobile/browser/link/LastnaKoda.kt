package com.safeer.mobile.browser.link

import android.content.Context
import android.util.Log
import com.safeer.mobile.browser.cast.HubKrmilnik
import com.safeer.mobile.browser.cast.HubPairing
import com.safeer.mobile.browser.cast.HubTls
import com.safeer.mobile.browser.cast.Seznanitve
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * »Pokazi mojo kodo«: ta telefon se prijavi srediscu (/cast/pair/qr/start), pokaze QR in 6 mest in caka, da ga dovoli
 * naprava, ki je ze v Safeer Linku. Isti postopek kot na racunalniku (core/link_hub.py). Ni v Link Core.
 */
object LastnaKoda {
    private const val TAG = "SafeerLastnaKoda"
    @Volatile private var seja = 0

    /** Cakajoca prijava: (osnova, odtis, telo za preklic). */
    @Volatile private var odprta: Triple<String, String, JSONObject>? = null

    /** Opusti kodo in to pove srediscu, da prijava ne visi do poteka. */
    fun prekini() {
        seja++
        val (osnova, odtis, telo) = odprta ?: return
        odprta = null
        Thread {
            try {
                post(HubTls.okhttp(graditelj(), odtis).first.build(), "$osnova/cast/pair/qr/cancel", telo)
            } catch (e: Exception) {
                Log.i(TAG, "Preklica kode ni bilo mogoce sporociti: ${e.javaClass.simpleName}")
            }
        }.start()
    }

    /** [pokazi] dobi kodo in SVG, [konec] pa (uspelo, razlog). Oboje na delovni niti. */
    fun zacni(context: Context, naslovHuba: String, idNaprave: String, ime: String,
              pokazi: (String, String) -> Unit, konec: (Boolean, String) -> Unit) {
        val app = context.applicationContext
        val moja = ++seja
        Thread({
            try {
                val osnova = HubPairing.httpBase(naslovHuba)
                if (!osnova.startsWith("https://")) { konec(false, "hub_brez_tls"); return@Thread }
                val skrivnost = PrijavnaKoda.skrivnost(16)
                val prevzem = PrijavnaKoda.skrivnost(24)
                val koda = PrijavnaKoda.sestMestna()
                // Prva zahteva sprejme potrdilo in si ga zapomni; vse naslednje so pripete nanj.
                val (graditelj, zaupnik) = HubTls.okhttp(graditelj(), null)
                val (status, o) = post(graditelj.build(), "$osnova/cast/pair/qr/start", JSONObject()
                    .put("device_id", idNaprave).put("name", ime).put("platform", HubKrmilnik.platforma(app))
                    .put("secret_sha256", PrijavnaKoda.sha256(skrivnost)).put("poll_secret", prevzem)
                    .put("code_sha256", PrijavnaKoda.sha256(koda)))
                val qrId = o.optString("qr_id")
                val odtis = zaupnik.videni.orEmpty().lowercase()
                if (status != 200 || qrId.isEmpty() || odtis.isEmpty()) {
                    konec(false, o.optString("code").ifBlank { "povezava_ni_uspela" }); return@Thread
                }
                if (moja != seja) return@Thread
                odprta = Triple(osnova, odtis, JSONObject().put("qr_id", qrId).put("device_id", idNaprave).put("poll_secret", prevzem))
                val naslov = osnova.removePrefix("https://")
                pokazi(koda, PrijavnaKoda.svg(PrijavnaKoda.povezava(qrId, skrivnost, odtis, naslov)))
                val pripet = HubTls.okhttp(graditelj(), odtis).first.build()
                val rok = android.os.SystemClock.elapsedRealtime() + o.optLong("expires_in_seconds", 300) * 1000
                while (moja == seja && android.os.SystemClock.elapsedRealtime() < rok) {
                    Thread.sleep(2000)
                    val (st, s) = try {
                        post(pripet, "$osnova/cast/pair/qr/status", JSONObject()
                            .put("qr_id", qrId).put("device_id", idNaprave).put("poll_secret", prevzem))
                    } catch (_: java.io.IOException) { continue }
                    if (st == 404) break
                    val zeton = s.optString("token")
                    if (st != 200 || !s.optBoolean("approved") || zeton.isEmpty()) continue
                    if (moja != seja) return@Thread
                    // Isti zapis kot HubPairing (control_token, odtis, seznam seznanitev).
                    val prefs = app.getSharedPreferences(HubPairing.PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit().putString(HubPairing.KEY_CONTROL_TOKEN, zeton).putString(HubTls.KEY_HUB_FP, odtis)
                        .putString("hub_url", "wss://$naslov/cast/ws").putString("hub_ticket_path", "/cast/ticket").apply()
                    Seznanitve.zapomni(app, odtis, zeton, "wss://$naslov/cast/ws")
                    odprta = null
                    konec(true, ""); return@Thread
                }
                if (moja == seja) konec(false, "qr_potekla")
            } catch (e: Exception) {
                Log.w(TAG, "Lastna koda ni uspela: ${e.javaClass.simpleName}")
                if (moja == seja) konec(false, "povezava_ni_uspela")
            }
        }, "safeer-lastna-koda").apply { isDaemon = true }.start()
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
