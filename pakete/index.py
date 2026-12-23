"""Baut pakete/index.json aus den YAML-Dateien in diesem Ordner und extern.json (Pakete aus anderen Repos).

Aufruf: python pakete/index.py
"""
import hashlib
import json
import pathlib
import re

ORDNER = pathlib.Path(__file__).parent
BASIS = "https://raw.githubusercontent.com/darktpg/challengeplugin/main/pakete/"
BESCHREIBUNG = json.loads((ORDNER / "texte.json").read_text("utf8"))


def feld(text, name):
    m = re.search(rf'^{name}:\s*"?([^"\n]+?)"?\s*$', text, re.M)
    return m.group(1) if m else ""


pakete = []
for datei in sorted(ORDNER.glob("*.yml")):
    roh = datei.read_bytes().replace(b"\r\n", b"\n")
    datei.write_bytes(roh)
    text = roh.decode("utf8")
    kennung = feld(text, "id")
    pakete.append({
        "api": int(feld(text, "api")), "id": kennung, "name": feld(text, "name"), "beschreibung": BESCHREIBUNG[kennung], "autor": feld(text, "autor"), "version": feld(text, "version"),
        "datei": datei.name, "url": BASIS + datei.name, "sha256": hashlib.sha256(roh).hexdigest(), "seite": "",
    })
extern = ORDNER / "extern.json"
if extern.exists():
    pakete += json.loads(extern.read_text("utf8"))
(ORDNER / "index.json").write_text(json.dumps({"pakete": pakete}, ensure_ascii=False, indent=2) + "\n", "utf8", newline="\n")
print(len(pakete), "Pakete")
