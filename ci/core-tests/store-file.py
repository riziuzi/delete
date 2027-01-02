"""R-07: the finished file for the Play Store, and what the public repository shows.
    python ci/core-tests/store-file.py <file.aab> --over <highest version number so far> [--words <file>] [--sounds <folder> ...]
--words: a text file with one private word per line (a name, an address, a number). It stays outside the repository.
--sounds: the folders with the licensed sounds (only on the owner's PC): none of these files may be in the repository.
"""
import hashlib, io, os, re, struct, subprocess, sys, zipfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

PAGE = 16384
KEYS = {
    "a private key": rb"-----BEGIN (?:RSA |EC |ENCRYPTED |OPENSSH )?PRIVATE KEY-----",
    "a Google key": rb"AIza[0-9A-Za-z_\-]{35}",
    "a secret key": rb"\bsk[-_](?:live|ant|proj)[-_][0-9A-Za-z_\-]{16,}",
    "a GitHub key": rb"\bgh[pousr]_[0-9A-Za-z]{36}\b",
    "a signed token": rb"\beyJhbGciOi[0-9A-Za-z_\-]{10,}\.[0-9A-Za-z_\-]{20,}\.",
    "a password": rb"(?i)\b(?:storePassword|keyPassword)\s*=\s*[\"'][^\"'$]{4,}[\"']",
}
# The one public contact address. It stands in the privacy text and on the public page, and nowhere else.
CONTACT, CONTACT_IN = b"rishiseco" + b"@gmail.com", ("privacy.txt", "bamboo-privacy.html")
MAIL = rb"(?i)\b[0-9a-z._%+\-]+@(?:gmail|outlook|hotmail|yahoo|icloud|proton|protonmail|rediffmail)\.[a-z]{2,4}\b"
PHONE = rb"(?<![0-9A-Za-z.+\-])\+91[ \-]?[6-9][0-9]{4}[ \-]?[0-9]{5}(?![0-9])"
NEVER = re.compile(r"(?i)\.(apk|aab|jks|keystore|p12|pem|mp3|wav|ogg|m4a|flac|opus)$|(^|/)(local\.properties|\.env)$|^bamboo/(private|features|film)/")
# GitHub signs its test APKs with keystore/utho.p12, which has been public since the first build. The key for the Play Store is another one and is not here.
TEST_KEY = ("app/build.gradle.kts", "bamboo/build.gradle.kts")
# The free sounds that have always been in the repository, and two old test files of build 1 (their bytes cannot be taken out of the history).
KNOWN = re.compile(r"^(app|bamboo)/src/main/res/raw/|^bamboo/build/|^creativity/round-[278]/(snd|img)/|^bamboo/src/main/assets/web/film/play/music\.ogg$|^keystore/utho\.p12$")
# A free chime that the licensed folders also use.
FREE = {"bamboo/src/main/res/raw/alarm_chime_nordic_a.ogg"}


def fields(b):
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
    """Every element of the manifest: its name and its attributes (a number is kept as written or as compiled)."""
    for n, el in fields(b):
        if n != 1: continue
        name, at, below = "", {}, []
        for f, v in fields(el):
            if f == 3: name = v.decode()
            elif f == 4:
                d = dict((x, y) for x, y in fields(v) if x in (2, 3)); at[d.get(2, b"").decode()] = d.get(3, b"").decode()
            elif f == 5: below.append(v)
        yield name, at
        for c in below: yield from nodes(c)


def aligned(so):
    """The smallest alignment of the parts of a library that are loaded."""
    if so[:4] != b"\x7fELF" or so[4] != 2: return 0
    at, size, n = struct.unpack_from("<Q", so, 32)[0], *struct.unpack_from("<HH", so, 54)
    al = [struct.unpack_from("<Q", so, at + k * size + 48)[0] for k in range(n) if struct.unpack_from("<I", so, at + k * size)[0] == 1]
    return min(al) if al else 0


def find(name, data, words, out):
    for what, p in KEYS.items():
        if re.search(p, data) and not (what == "a password" and name.endswith(TEST_KEY)): out.append(f"{name}: {what}")
    # A .riv file names the makers of its fonts.
    for m in set() if name.endswith(".riv") else set(re.findall(MAIL, data)) - ({CONTACT} if name.endswith(CONTACT_IN) else set()): out.append(f"{name}: a private email")
    if re.search(PHONE, data): out.append(f"{name}: a phone number")
    low = data.lower()
    for k, w in enumerate(words, 1):
        if w.encode().lower() in low or w.encode("utf-16-le").lower() in low: out.append(f"{name}: private word {k}")


def main(a):
    over = int(a[a.index("--over") + 1]) if "--over" in a else 0
    words = [w.strip() for w in open(a[a.index("--words") + 1], encoding="utf8") if w.strip()] if "--words" in a else []
    wrong, z = [], zipfile.ZipFile(a[0])
    l = list(nodes(z.read("base/manifest/AndroidManifest.xml")))
    man = next((v for t, v in l if t == "manifest"), {}); sdk = next((v for t, v in l if t == "uses-sdk"), {})
    app = next((v for t, v in l if t == "application"), {})
    code = int(man.get("versionCode") or 0)
    if code <= over: wrong.append(f"version number {code}, and {over} was there already")
    if man.get("versionName") != "1.0": wrong.append(f"version {man.get('versionName')}")
    if sdk.get("targetSdkVersion") != "36": wrong.append(f"target {sdk.get('targetSdkVersion')}")
    if app.get("debuggable") == "true": wrong.append("a debug file")
    libs = [n for n in z.namelist() if n.endswith(".so")]
    small = [n for n in libs if ("/arm64-v8a/" in n or "/x86_64/" in n) and aligned(z.read(n)) < PAGE]
    wrong += [f"{n}: not for 16 KB pages" for n in small]
    for n in z.namelist():
        if not n.startswith("BUNDLE-METADATA/"): find(n, z.read(n), words, wrong)
    # What GitHub shows: every file of the newest commit and everything that is about to be committed.
    names = subprocess.run(["git", "ls-files", "-z"], capture_output=True).stdout.decode().split("\0")[:-1]
    for n in names:
        if NEVER.search(n) and not KNOWN.search(n): wrong.append(f"repository: {n}")
    hit = []
    known = {}
    if "--sounds" in a:
        for top in a[a.index("--sounds") + 1:]:
            for d, _, fs in os.walk(top):
                for f in fs:
                    if f.lower().endswith((".ogg", ".mp3", ".wav", ".m4a")):
                        b = open(os.path.join(d, f), "rb").read(); known[hashlib.sha1(b"blob %d\0" % len(b) + b).hexdigest()] = f
    blob = subprocess.run(["git", "ls-files", "-s", "-z"], capture_output=True).stdout.decode().split("\0")[:-1]
    for r in blob:
        if r.split()[1] in known and r.split("\t", 1)[1] not in FREE: wrong.append("repository: a licensed sound, " + r.split("\t", 1)[1])
    todo = [(r.split()[1], r.split("\t", 1)[1]) for r in blob if "/build/" not in r and not r.split("\t", 1)[1].startswith((".gradle/", "build/"))]
    got = subprocess.run(["git", "cat-file", "--batch"], input="".join(h + "\n" for h, _ in todo).encode(), capture_output=True).stdout
    f = io.BytesIO(got)
    for _, n in todo:
        d = f.read(int(f.readline().split()[2])); f.read(1)
        find("repository: " + n, d, words, hit)
    wrong += hit
    print(f"R-07: version {man.get('versionName')} ({code}), target {sdk.get('targetSdkVersion')}, {len(libs)} libraries, {len(todo)} files of the repository, {len(known)} licensed sounds looked for: {'right' if not wrong else 'WRONG'}")
    for w in wrong[:60]: print("  " + w)
    return bool(wrong)


sys.exit(main(sys.argv[1:]))
