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
if napake:
    sys.exit("NAPAKA seznanitev: " + ", ".join(napake))
print("preveri_seznanitev: OK")
