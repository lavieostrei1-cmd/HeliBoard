"""Static checks for the installable preview (no Android SDK required)."""
from pathlib import Path
import json
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
ANDROID = "{http://schemas.android.com/apk/res/android}"
src = ROOT / "app/src"
manifest = ET.parse(src / "main/AndroidManifest.xml")
assert manifest.find("application").get(ANDROID + "allowBackup") == "false"
assert all(perm.get(ANDROID + "name") != "android.permission.INTERNET"
           for perm in manifest.findall("uses-permission"))
assert 'applicationId = "com.lavietype.keyboard"' in (ROOT / "app/build.gradle.kts").read_text()
for variant, suffix in (("main", ""), ("debug", ".debug"), ("debugNoMinify", ".debug")):
    for filename, authority in (("clip_provider.xml", ".clipprovider"), ("gesture_data.xml", ".provider")):
        value = ET.parse(src / variant / "res/values" / filename).getroot().find("string").text
        assert value == "com.lavietype.keyboard" + suffix + authority

method = ET.parse(src / "main/res/xml/method.xml")
hebrew = [s for s in method.findall("subtype") if s.get(ANDROID + "languageTag") == "he"]
assert len(hebrew) == 2
for subtype in hebrew:
    assert "FUNCTIONAL:functional_keys_hebrew_left" in subtype.get(ANDROID + "imeSubtypeExtraValue")
layout = json.loads((src / "main/assets/layouts/functional/functional_keys_hebrew_left.json").read_text())
assert layout[0][0]["label"] == "delete"
assert layout[0][1]["type"] == "placeholder"
assert layout[0][2]["label"] == "shift"
assert sum(k.get("label") == "delete" for row in layout for k in row) == 1

asset = src / "main/assets/dicts/main_he.combined"
lines = [line for line in asset.read_text(encoding="utf-8").splitlines() if not line.startswith("#")]
assert lines[0].startswith("dictionary=main:he,locale=he,")
words = [line.strip().split(",")[0][5:] for line in lines if line.strip().startswith("word=")]
bigrams = [line.strip().split(",")[0][7:] for line in lines if line.strip().startswith("bigram=")]
assert len(words) == len(set(words)) >= 35000
assert len(bigrams) >= 4500 and set(bigrams) <= set(words)
assert all(0 <= int(re.search(r",f=(\d+)", line)[1]) <= 255 for line in lines[1:] if line.strip())
seed = ROOT / "lavie-assets/hebrew-starter.combined"
seed_words = [line.strip().split(",")[0][5:] for line in seed.read_text(encoding="utf-8").splitlines() if line.strip().startswith("word=")]
assert set(seed_words) <= set(words)
for notice in ("hebrew-data.md", "IAHLTWiki-LICENSE.txt", "IAHLTknesset-LICENSE.txt", "wordfreq-NOTICE.md"):
    assert (src / "main/assets/lavie_licenses" / notice).is_file()
# The binary encoder expects conditional scores at least as large as the target's
# unigram, before it compresses to four bits. Validate source-target integrity.
freq = {}
pairs = []
left = None
for line in lines[1:]:
    entry = line.strip()
    if entry.startswith("word="):
        left, score = entry[5:].split(",f=")
        freq[left] = int(score)
    elif entry.startswith("bigram="):
        right, score = entry[7:].split(",f=")
        pairs.append((left, right, int(score)))
assert len(pairs) == len(set((a,b) for a,b,_ in pairs))
assert all(a in freq and b in freq and score >= freq[b] for a,b,score in pairs)
print("Preview static checks passed: app ID, providers, privacy defaults, Hebrew layout and expanded dictionary.")
