#!/usr/bin/env python3
"""Pravilo lastnika (25. 11. 2026): pri seznanitvi so QR koda, 6-mestna koda in vnos kode vidni brez klika."""
import pathlib
import sys

stran = (pathlib.Path(__file__).resolve().parent.parent / "assets/link/index.html").read_text(encoding="utf-8")
zaslon = stran.split('id="zaslonSeznanitev"', 1)[1].split("</section>", 1)[0]
napake = [i for i in ("mojaQr", "mojaStevilke", "vnosKode") if f'id="{i}"' not in zaslon]
if 'id="vnosKodeBlok" hidden' in stran:
    napake.append("vnos kode je skrit")
if 'id="panelKodaDruge" open' not in stran:
    napake.append("vnos kode druge naprave ni odprt")
# »Pozabi to napravo« je sesul aplikacijo: storitev, zagnana s startForegroundService, mora poklicati startForeground.
sprejemnik = (pathlib.Path(__file__).resolve().parent.parent / "src/main/kotlin/com/safeer/mobile/browser/link/LinkSprejemnik.kt").read_text(encoding="utf-8")
if "stopService(" not in sprejemnik.split("fun ustavi(", 1)[1].split("/**", 1)[0]:
    napake.append("ustavi() ne uporabi stopService")
hub = (pathlib.Path(__file__).resolve().parent.parent / "src/main/kotlin/com/safeer/mobile/browser/cast/HubStoritev.kt").read_text(encoding="utf-8")
if "stopService(" not in hub.split("fun izklopi(", 1)[1].split("/**", 1)[0]:
    napake.append("izklopi() ne uporabi stopService")
most = (pathlib.Path(__file__).resolve().parent.parent / "src/main/kotlin/com/safeer/mobile/browser/link/LinkMost.kt").read_text(encoding="utf-8")
cast = pathlib.Path(__file__).resolve().parent.parent / "src/main/kotlin/com/safeer/mobile/browser/cast"
pozabi = most.split("fun pozabiNapravo(", 1)[1].split("@JavascriptInterface", 1)[0]
if ("KrogNaprave.pozabiNapravo(" not in pozabi or "HubPairing.odidi(" not in (cast / "KrogNaprave.kt").read_text(encoding="utf-8")
        or "/cast/devices/leave" not in (cast / "HubPairing.kt").read_text(encoding="utf-8")):
    napake.append("»Pozabi« naprave ne odjavi s sredisca (nova koda je potem zavrnjena: id_zaseden)")
# Pregleda 27. 12. 2026: odjava brise tudi prejsnje sredisce in med njo ne nastane nova povezava ali zapis.
krog = (cast / "KrogNaprave.kt").read_text(encoding="utf-8")
lastna = (cast.parent / "link/LastnaKoda.kt").read_text(encoding="utf-8")
for k in ("prejsnji_hub_url", "prejsnji_control_token", "prejsnji_hub_fp", "prejsnji_hub_ticket_path"):
    if f'"{k}"' not in krog.split("KLJUCI_ODJAVE = listOf(", 1)[-1].split(")", 1)[0]:
        napake.append("odjava ne pobrise " + k)
if "if (odjavljam) return null" not in most or "LastnaKoda.prekini()" not in pozabi:
    napake.append("med odjavo lahko nastane nova povezava")
if "KrogNaprave.zapisiPovezavo(app, oznaka)" not in lastna:
    napake.append("seznanitev z lastno kodo po odjavi se zapise poverilnice")
# CodeRabbit 2.1.250: seznanitev po odjavi javi neuspeh, sporocilo po odjavi ostane vidno.
if (cast / "HubPairing.kt").read_text(encoding="utf-8").count("if (!shraniZeton(app,") != 2:
    napake.append("seznanitev po odjavi javi uspeh")
import re
html = (pathlib.Path(__file__).resolve().parent.parent / "assets/link/index.html").read_text(encoding="utf-8")
if any('id="opombaPozabi"' in z for z in re.findall(r'<section class="zaslon\b.*?</section>', html, re.S)):
    napake.append("sporocilo po odjavi je v skritem zaslonu")
js = (pathlib.Path(__file__).resolve().parent.parent / "assets/link/link.js").read_text(encoding="utf-8")
if 'preimenovanje_ni_uspelo") besedilo("opombaDeljenje", sporocilo)' not in js:
    napake.append("napaka preimenovanja ni vidna v plosci")
if "}) Seznanitve.zapomni" in lastna:
    napake.append("lastna koda zapise seznanitev zunaj kljucavnice odjave")
if "KrogNaprave.zaOznako(dejavnost, oznaka)" not in most:
    napake.append("rocna koda zapise sredisce zunaj kljucavnice odjave")
if 'if (stanje.seznanjen && !pozabiPotrjujem) besedilo("opombaPozabi", "");' not in js:
    napake.append("po novi seznanitvi ostane sporocilo o odjavi")
if napake:
    sys.exit("NAPAKA seznanitev: " + ", ".join(napake))
print("preveri_seznanitev: OK")
