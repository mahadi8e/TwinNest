#!/usr/bin/env python3
"""Static regression checks for TwinNest's host appearance resources."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1] / "app/src/main"
res = root / "res"
android = "{http://schemas.android.com/apk/res/android}"
styles = ET.parse(res / "values/tn_appearance_styles.xml").getroot()
assert len(styles) == 84
keys = ["tnBackground","tnSurface","tnControl","tnStroke","tnInk","tnDim","tnAccent","tnAction","tnSelected"]
pairs = [("tnInk","tnBackground"),("tnInk","tnSurface"),("tnDim","tnSurface"),("tnDim","tnControl"),("tnInk","tnAction"),("tnInk","tnSelected")]
def luminance(hexcolor):
    rgb = [int(hexcolor[i:i+2], 16) / 255 for i in (1,3,5)]
    linear = [v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4 for v in rgb]
    return sum(a*b for a,b in zip(linear,(.2126,.7152,.0722)))
def contrast(a,b):
    x,y = sorted((luminance(a),luminance(b)))
    return (y+.05)/(x+.05)
for node in styles:
    p={i.attrib["name"]:i.text for i in node}
    assert set(p)==set(keys)
    for a,b in pairs:
        assert contrast(p[a],p[b])>=4.5,(node.attrib["name"],a,b)
    if node.attrib["name"].startswith("TnAppearance_Night_5_"):
        assert p["tnBackground"]=="#000000"
    assert contrast(p["tnAccent"],p["tnSelected"])>=3.0
manifest = ET.parse(root / "AndroidManifest.xml").getroot()
aliases = manifest.findall("./application/activity-alias")
assert len(aliases)==4 and len([a for a in aliases if a.get(android+"enabled")=="true"])==1
assert all(a.get(android+"targetActivity")==".view.main.WelcomeActivity" for a in aliases)
assert all((res / "drawable" / (a.get(android+"icon").split("/")[-1]+".xml")).is_file() for a in aliases)
assert not any("GmsManagerActivity" in a.get(android+"name","") for a in manifest.findall("./application/activity"))
settings = (res/"xml/setting.xml").read_text()
assert "appearance_center" in settings and "gms_manager" not in settings
java = (root/"java/top/niunaijun/blackboxa/appearance/AppearanceSettings.java").read_text()
assert {n.attrib["name"] for n in styles} == set(re.findall(r"R\.style\.(TnAppearance_\w+)",java))
assert all(a.get(android+"name") in java for a in aliases)
print("PASS: 84 palettes, text contrast, navigation contrast, AMOLED background, 4 launcher aliases, settings entry and style references")
