"""Preklop huba brez nove kode (TV hub-preklop-1012): vezava preverjena v izvorni kodi."""
import pathlib
import re
import sys

mapa = pathlib.Path(__file__).parent.parent / "src/main/kotlin/com/safeer/mobile/browser"
k, seznanitve, klient, sprejemnik = ((mapa / ime).read_text(encoding="utf-8") for ime in (
    "cast/HubDiscovery.kt", "cast/Seznanitve.kt", "cast/CastSenderClient.kt", "link/LinkSprejemnik.kt"))
preverbe = {
    "odlocitev IzvolitevHuba.obPreklopu": "IzvolitevHuba.obPreklopu(" in k,
    "preverba huba pripne kljuc iz kroga": "HubTls.okhttp(g, pripeti, kljuc)" in k,
    "po zaupanju prek kroga steje tudi pripet odtis": re.search(r"fun jeSeznanjena[\s\S]{0,300}HubTls\.pripetiOdtis", k),
    "sejni zeton se ne shrani med seznanitve": "IzvolitevHuba.jeZetonSeznanitve(zeton)" in seznanitve,
    "sejni zeton se po prijavi s podpisom shrani": 'shraniSejo(j2.optString("session_token"))' in klient,
    "sejni zeton velja le ob pripetem odtisu in ne prepise pravega": re.search(
        r'fun shraniSejo[\s\S]{0,500}HubTls\.pripetiOdtis[\s\S]{0,300}startsWith\("saf_seja_"\)', klient),
    "sprejemnik se brez zetona poveze, ce je potrdilo pripeto": "z == null || odtis == null" not in sprejemnik
        and "odtis == null) return" in sprejemnik,
    "sprejemnik se zazene tudi samo s pripetim odtisom": "control_token" not in sprejemnik.split("fun jeSeznanjen")[1].split("fun zagotovi")[0],
}
lastna = (mapa / "link/LastnaKoda.kt").read_text(encoding="utf-8")
preverbe["lastna koda ne gre po omrezju, niti zgoscena"] = "code_sha256" not in lastna and '"pake_pb"' in lastna
preverbe["odtis se izve pred prijavo"] = "/cast/pair/qr/odprto" in lastna
preverbe["zeton samo z dokazom (koda ali QR)"] = "p.izziv.zaupaZetonu(" in lastna and "p !== prva" not in lastna
# Po seznanitvi se naslov sredisca prebere na novo, sicer kartica kaze staro, najdeno pred seznanitvijo (10. 12. 2026).
js = (pathlib.Path(__file__).parent.parent / "assets/link/link.js").read_text(encoding="utf-8")
uspeh = js.split('vrsta === "seznanitev"')[1].split("} else {")[0]
preverbe["po seznanitvi se stanje prebere na novo"] = "osveziStanje()" in uspeh
# Oglas brez poti za vstopnico da staro pot, ki je nobeno sredisce ne streze (404, 10. 12. 2026).
preverbe["stara pot vstopnice se preslika v /cast/ticket"] = re.search(
    r'fun ticketPath\(\)[^\n]*"/api/auth/ws-ticket"[^\n]*"/cast/ticket"', klient)
# Preklic med iskanjem sredisc in tik pred sprejemom mora obveljati.
most = (mapa / "link/LinkMost.kt").read_text(encoding="utf-8")
moja = most.split("fun mojaKoda()")[1].split("fun potrdiMojoKodo")[0]
preverbe["preklic med iskanjem sredisc obvelja"] = "ob != LastnaKoda.stanje()" in moja
preverbe["preklic in sprejem sta pod isto kljucavnico"] = re.search(
    r"@Synchronized\s+fun prekini[\s\S]*synchronized\(this\) \{\s+if \(moja != seja\)[^\n]*\n\s+shrani =", lastna)
# Sredisce in program delita EN krog: dva primerka si na disku prepisujeta clane in umike, umik ne pobrise dovoljenj (27. 12. 2026).
krmilnik = (mapa / "cast/HubKrmilnik.kt").read_text(encoding="utf-8")
preverbe["sredisce uporablja skupni krog"] = re.search(r"HubUsmerjevalnik\(NastavitveShramba\(app\), krogZaupanja = KrogNaprave\.krog\(app\)", krmilnik)
preverbe["sredisce pozna naprave s polnim dostopom"] = "u.sosedJamci = { id -> KrogNaprave.imaPolnDostop(app, id) }" in krmilnik
zavrnitev = js.split('vrsta === "kodaNiSprejeta"')[1].split('vrsta === "seznanitev"')[0]
preverbe["zavrnjena naprava izve razlog, vnos kode se zapre"] = zavrnitev.count('razlog === "id_zaseden"') == 2 and js.count("napIdZaseden:") == 6
# Odprto sredisce (nepreverjen odgovor) se shrani sele po uspeli seznanitvi.
seznani = most.split("fun seznani()")[1].split("fun potrdiKodo")[0]
preverbe["sredisce se shrani sele po seznanitvi"] = 'putString("hub_url"' not in seznani
# HubPairing zapise seznanitev z naslovom iz nastavitev PRED to potjo: po shranitvi naslova jo zapisemo znova.
preverbe["seznanitev se zapise z novim naslovom"] = re.search(
    r'putString\("hub_url", cakaNaslov\)[\s\S]{0,200}Seznanitve\.zapomniTrenutno\(', most)
for opis, ok in preverbe.items():
    print("  OK  " if ok else "  NAPAKA", opis)
sys.exit(0 if all(preverbe.values()) else 1)
