"""R-01: what the finished file for the Play Store asks for. Exactly this list, and no service that it must not have.
    python ci/core-tests/store-permissions.py <file.aab>          (or an AndroidManifest.xml)
"""
import sys, zipfile, xml.etree.ElementTree as E

WANT = {"android.permission." + n for n in """INTERNET ACCESS_NETWORK_STATE RECORD_AUDIO CAMERA ACCESS_COARSE_LOCATION ACTIVITY_RECOGNITION POST_NOTIFICATIONS
 FOREGROUND_SERVICE FOREGROUND_SERVICE_SPECIAL_USE USE_FULL_SCREEN_INTENT USE_EXACT_ALARM SCHEDULE_EXACT_ALARM SYSTEM_ALERT_WINDOW RECEIVE_BOOT_COMPLETED
 VIBRATE WAKE_LOCK ACCESS_NOTIFICATION_POLICY PACKAGE_USAGE_STATS""".split()} | {"com.android.vending.BILLING"}
# Pages and helpers of the page "Test". The file for the Play Store has none of them.
TESTS = ("VideoTestActivity", "SleepTestActivity", "OnActivity", "TryReceiver", "TestAlarmService")
# A name of the app's own, which Android's library adds. It is no permission that somebody is asked for.
OWN = "com.riziuzi.bamboo.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"


def fields(b):
    """The fields of one message in Google's binary form: number and value."""
    i = 0
    def num():
        nonlocal i
        n = s = 0
        while True:
            c = b[i]; i += 1; n |= (c & 127) << s; s += 7
            if c < 128: return n
    while i < len(b):
        k = num()
        if k & 7 == 2:
            n = num(); yield k >> 3, b[i:i + n]; i += n
        elif k & 7 == 0: yield k >> 3, num()
        else: i += 8 if k & 7 == 1 else 4


def nodes(b):
    """Every element of the manifest in an .aab: its name and its attributes."""
    for n, el in fields(b):
        if n != 1: continue
        name, at, below = "", {}, []
        for f, v in fields(el):
            if f == 3: name = v.decode()
            elif f == 4: d = dict((x, y) for x, y in fields(v) if x in (2, 3)); at[d.get(2, b"").decode()] = d.get(3, b"").decode()
            elif f == 5: below.append(v)
        yield name, at
        for c in below: yield from nodes(c)


def main(path):
    if path.endswith(".xml"): l = [(e.tag, {k.split("}")[-1]: v for k, v in e.attrib.items()}) for e in E.parse(path).iter()]
    else: l = list(nodes(zipfile.ZipFile(path).read("base/manifest/AndroidManifest.xml")))
    got = {a["name"] for t, a in l if t.startswith("uses-permission")} - {OWN}
    wrong = [f"not planned: {p}" for p in sorted(got - WANT)] + [f"missing: {p}" for p in sorted(WANT - got)]
    for t, a in l:
        if t != "service": continue
        if "ACCESSIBILITY" in a.get("permission", "").upper(): wrong.append(f"Accessibility: {a['name']}")
        if a.get("foregroundServiceType") and a["foregroundServiceType"] not in ("specialUse", "1073741824", "0x40000000"): wrong.append(f"{a['name']}: {a['foregroundServiceType']}")
        if a.get("name", "").endswith("DeskCheckService"): wrong.append("the old desk camera")
    wrong += [f"a test page: {a['name']}" for _, a in l if a.get("name", "").split(".")[-1] in TESTS]
    if not any(t == "service" for t, _ in l): wrong.append("the file could not be read")
    print(f"R-01: {len(got)} permissions, {'right' if not wrong else 'WRONG'}"); [print("  " + w) for w in wrong]
    return bool(wrong)


sys.exit(main(sys.argv[1]))
