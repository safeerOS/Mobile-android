#!/usr/bin/env python3
"""Tedenski pregled 4. 11. 2026: telefon je izvedel vsak control.command katerekoli naprave v Linku.

Preveri, da gre vsak dohodni ukaz in vsako samodejno odpiranje (stran, zaslon, usklajevanje) skozi cast/Dostop, preden
se kaj izvede. Pravila sama preveri DostopPravilaTest.kt (ista kot na TV).
  python3 tests/preveri_dostop.py [koren_repozitorija]
"""
import re
import sys
from pathlib import Path

koren = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parent.parent
SRC = koren / "src/main/kotlin/com/safeer/mobile/browser"
napake = []


def telo(pot, zacetek):
    s = (SRC / pot).read_text(encoding="utf-8")
    i = s.find(zacetek)
    if i < 0:
        napake.append(f"{pot}: ne najdem »{zacetek}«")
        return ""
    return s[i:i + 4000]


def pred(besedilo, prvo, drugo, opis):
    a = besedilo.find(prvo)
    b = besedilo.find(drugo)
    if a < 0 or b < 0 or a > b:
        napake.append(opis)


t = telo("link/LinkSprejemnik.kt", "private fun izvediUkaz(")
pred(t, "Dostop.smeDejanje(", "Daljinec.izvedi(", "LinkSprejemnik.izvediUkaz: Daljinec.izvedi brez Dostop.smeDejanje")
t = telo("link/LinkSprejemnik.kt", "private fun prejmi(")
pred(t, "Dostop.smeSporocilo(", "odpriStran(", "LinkSprejemnik.prejmi: stran/zaslon brez Dostop.smeSporocilo")
t = telo("link/LinkMost.kt", "nov.onControl = {")
pred(t, "Dostop.smeDejanje(", "Daljinec.izvedi(", "LinkMost.onControl: Daljinec.izvedi brez Dostop.smeDejanje")
t = telo("link/LinkMost.kt", "private fun prejmiDeljenje(")
pred(t, "Dostop.smeSporocilo(", "odpriVBrskalniku(", "LinkMost.prejmiDeljenje: stran brez Dostop.smeSporocilo")
t = telo("cast/CastSenderClient.kt", '"sync.data" -> {')
pred(t, 'Dostop.smeSporocilo(', "onSyncData?.invoke(", "CastSenderClient: sync.data brez Dostop.smeSporocilo")

# S9: streznik datotek - izklop ustavi in preklice zetone, vsaka zahteva preveri stikalo in dostop imetnika zetona.
t = telo("link/DatotekeStreznik.kt", "private fun postrezi(")
pred(t, "vklopljeno(ctx)", "contentResolver", "DatotekeStreznik.postrezi: brez preverbe vklopljeno()")
pred(t, "Dostop.smeDejanje(", "contentResolver", "DatotekeStreznik.postrezi: brez preverbe dostopa imetnika zetona")
t = telo("link/DatotekeStreznik.kt", "fun ustavi()")
pred(t, "zetoni.clear()", "tece.set(false)", "DatotekeStreznik.ustavi: zetoni ostanejo")
t = telo("link/DatotekeStreznik.kt", "fun nastavi(context: Context, vklop: Boolean)")
pred(t, "if (!vklop) ustavi()", "}", "DatotekeStreznik.nastavi: izklop ne ustavi streznika")

# Neodvisni pregled 4. 11. 2026 09:10: podedovan dostop samo za kljuce iz lastnega zapisa, zapisanega pred Linkom.
man = (koren / "AndroidManifest.xml").read_text(encoding="utf-8")
if 'android:name="com.safeer.mobile.browser.SafeerAplikacija"' not in man:
    napake.append("AndroidManifest: application brez SafeerAplikacija (Dostop.zapomniZnane se ne zazene pred Linkom)")
t = telo("SafeerAplikacija.kt", "override fun onCreate()")
pred(t, "super.onCreate()", "Dostop.zapomniZnane(this)", "SafeerAplikacija.onCreate: brez Dostop.zapomniZnane")
# Od 9. 12. 2026 (V2) podeduje DostopShramba: z mejo telefona (Dostop jo nastavi ob prvem dotiku) in z lastnim zapisom znanih kljucev.
t = telo("cast/Dostop.kt", "init {")
if "DostopShramba.mejaPodedovanja = MEJA_TELEFONA" not in t:
    napake.append("Dostop: meja podedovanja telefona ni nastavljena v DostopShramba")
t = telo("cast/DostopShramba.kt", "private fun nalozen(")
if 'mejaPodedovanja, znaniPrej = prefs.getStringSet("znani_ob_uvedbi"' not in t:
    napake.append("DostopShramba.nalozen: podedovani brez meje telefona ali lastnega zapisa znanih kljucev")

# Slepi pregled 9. 12. 2026: manjkajoc zapis znanih kljucev ne sme odpreti dostopa (fail-closed, kot pred V2), in ukazi telefona
# ne dobijo porocitve polnega dostopa (je ni imel Dostop.zmoznosti).
if "DostopShramba.znaniObvezni = true" not in open(SRC / "cast/Dostop.kt", encoding="utf-8").read():
    napake.append("Dostop: znaniObvezni ni vklopljen (manjkajoc zapis znanih kljucev bi odprl dostop)")
if "?: if (znaniObvezni) emptySet() else null" not in t:
    napake.append("DostopShramba.nalozen: manjkajoc zapis znanih kljucev ne vrne praznega nabora, ko je znaniObvezni")
if "porocitev = false" not in telo("cast/Dostop.kt", "fun zmoznosti("):
    napake.append("Dostop.zmoznosti: ukazi telefona ne smejo dobiti porocitve polnega dostopa")

# Vsak klic Daljinec.izvedi v izvorni kodi mora biti v enem od zgornjih (novega mesta brez preverbe ni).
klici = [str(p.relative_to(SRC)) for p in SRC.rglob("*.kt") if re.search(r"Daljinec\.izvedi\(", p.read_text(encoding="utf-8"))]
for k in klici:
    if k not in ("link/LinkSprejemnik.kt", "link/LinkMost.kt"):
        napake.append(f"{k}: Daljinec.izvedi zunaj preverjenih poti")

# Tedenski pregled 9. 12. 2026 V2: Dostop in DostopShramba sta imela vsak svoj predpomnilnik istega zapisa
# safeer_dostop/naprave in oba sta pisala cel zemljevid - odvzet dostop se je vrnil (umik druge naprave je zapisal star
# zemljevid). Kot na TV: zapis dovoljenj bere in pise samo DostopShramba.
dostop = (SRC / "cast/Dostop.kt").read_text(encoding="utf-8")
if re.search(r"KLJUC_NAPRAVE|putString\(|private var zapis", dostop):
    napake.append("cast/Dostop.kt: lasten zapis dovoljenj (mora iti skozi DostopShramba)")
for fn in ("fun zmoznosti(", "fun nastavi("):
    t = telo("cast/Dostop.kt", fn)
    if "DostopShramba." not in t[:600]:
        napake.append(f"cast/Dostop.kt {fn}: ne gre skozi DostopShramba")

if napake:
    for n in napake:
        print("  NAPAKA", n)
    print(f"DOSTOP: {len(napake)} napak")
    sys.exit(1)
print("DOSTOP: OK")
