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
if napake:
    sys.exit("NAPAKA seznanitev: " + ", ".join(napake))
print("preveri_seznanitev: OK")
