#!/usr/bin/env python3
"""Nastavitve, ki jih noben preizkus Kotlina ne vidi: brez varnostne kopije, brez preusmeritev, cooldown."""
import pathlib
import sys

koren = pathlib.Path(__file__).resolve().parent.parent
napake = []


def preveri(pot, niz, opis, stevilo=1):
    datoteka = koren / pot
    if not datoteka.is_file() or datoteka.read_text(encoding="utf-8").count(niz) < stevilo:
        napake.append(f"{pot}: {opis}")


for niz in ('android:allowBackup="false"', 'android:dataExtractionRules="@xml/izvoz_podatkov"',
            'android:fullBackupContent="@xml/varnostna_kopija"'):
    preveri("AndroidManifest.xml", niz, f"manjka {niz} (zetoni Linka bi sli v varnostno kopijo)")
for oddelek in ("<cloud-backup>", "<device-transfer>"):
    preveri("res/xml/izvoz_podatkov.xml", oddelek, f"manjka {oddelek}")
preveri("res/xml/izvoz_podatkov.xml", '<exclude domain="sharedpref" />', "nastavitve niso izkljucene", 2)
preveri("src/main/kotlin/com/safeer/mobile/browser/link/QrPrijavaActivity.kt", "povezava.instanceFollowRedirects = false",
        "klic z zetonom sledi preusmeritvam")
vnosi = (koren / ".github/dependabot.yml").read_text(encoding="utf-8").count("package-ecosystem:")
preveri(".github/dependabot.yml", "default-days: 7", "vsak vnos potrebuje cooldown", vnosi)

if napake:
    print("preveri_nastavitve: PADEL\n  " + "\n  ".join(napake))
    sys.exit(1)
print("preveri_nastavitve: OK")
