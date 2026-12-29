"""Verify the actual native ABIs of the single generated debug APK."""
from pathlib import Path
import sys
from zipfile import ZipFile

expected = set(sys.argv[1:])
if not expected:
    raise SystemExit("Expected ABI list is required")
root = Path(__file__).resolve().parents[2]
apks = list((root / "app/build/outputs/apk/debug").glob("*-debug*.apk"))
if len(apks) != 1:
    raise SystemExit(f"Expected exactly one APK, found {len(apks)}")
with ZipFile(apks[0]) as apk:
    abis = {p.split("/")[1] for p in apk.namelist()
            if p.startswith("lib/") and p.endswith(".so") and len(p.split("/")) >= 3}
if abis != expected:
    raise SystemExit(f"ABI mismatch: expected {sorted(expected)}, got {sorted(abis)}")
print(f"PASS: {apks[0].name}, native ABIs {sorted(abis)}, {apks[0].stat().st_size} bytes")
