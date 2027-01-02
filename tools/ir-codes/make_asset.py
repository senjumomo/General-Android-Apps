#!/usr/bin/env python3
"""Builds the app's code list from generated.tsv plus a few SmartIR recordings.

Round 1 is every format IRremoteESP8266 can produce plus ten recordings of the
likeliest ones. Round 2 is what round 1 cannot say: formats only
arduino-heatpumpir knows, and recordings the library does not recognise.
Round 3 is mbo.py: the variants used by the maker of the Daytek AC.

Usage: make_asset.py <build dir> <IRremoteESP8266> <SmartIR> <Flipper-IRDB> <out.json>
"""
import base64, json, re, subprocess, sys
from pathlib import Path

build, lib, smartir, flipper, out = map(Path, sys.argv[1:6])

# Best guesses for the Daytek remote first: its Quiet/Health/Eco/Turbo/Display
# keys and two swing keys match TCL112AC, then Haier. The AUX and Chigo formats
# follow because other Daytek remotes (YK-F/010, ZH/JT-03) belong to them.
LIKELY = ["TCL112AC", "HAIER_AC160", "HAIER_AC_YRW02", "HAIER_AC176", "HAIER_AC",
          "ELECTRA_AC", "smartir-1961", "smartir-2420",
          "GOODWEATHER", "smartir-1580", "smartir-1581", "smartir-1582",
          "MIDEA", "COOLIX", "GREE", "KELVINATOR", "KELON", "WHIRLPOOL_AC"]
SMARTIR = {"1900": "TCL recording A", "1901": "TCL recording B",
           "1320": "Haier recording A", "1321": "Haier recording B", "1322": "Haier recording C",
           "1961": "AUX recording A", "2420": "AUX recording B",
           "1580": "Chigo recording A", "1581": "Chigo recording B", "1582": "Chigo recording C"}
NAMES = {"TCL112AC": "TCL", "ELECTRA_AC": "AUX / Electra", "GOODWEATHER": "Chigo / Goodweather",
         "HAIER_AC": "Haier (basic)", "HAIER_AC160": "Haier 160", "HAIER_AC176": "Haier 176",
         "HAIER_AC_YRW02": "Haier YR-W02", "KELON": "Hisense / Kelon", "WHIRLPOOL_AC": "Whirlpool",
         "LG": "LG", "LG2": "LG 2", "COOLIX": "Midea / Coolix", "TECO": "Teco"}


def pretty(protocol):
    if protocol in NAMES:
        return NAMES[protocol]
    words = protocol.replace("_AC", " ").replace("_", " ").split()
    return re.sub(r"([a-z])(\d)", r"\1 \2", " ".join(w.capitalize() for w in words))


def brand_table():
    table = {}
    for line in (lib / "SupportedProtocols.md").read_text().splitlines():
        cells = re.findall(r"\[([^\]]+)\]", line)
        if line.startswith("| [") and len(cells) >= 2:
            table.setdefault(cells[0].lower(), []).append(cells[1])
    return table


def brands(protocol, table):
    key = protocol.replace("_", "").lower()
    hits = [k for k in table if key.startswith(k)]
    names = table[max(hits, key=len)] if hits else []
    return [n for n in dict.fromkeys(names) if n.lower() != "unknown"]


def broadlink(code):
    """Broadlink base64 -> microseconds. Ticks are 8192/269 us; 0 escapes a 16-bit value."""
    raw = base64.b64decode(code)
    assert raw[0] == 0x26, "not an IR packet"
    data, us, i = raw[4:4 + int.from_bytes(raw[2:4], "little")], [], 0
    while i < len(data):
        if data[i] == 0:
            value, i = int.from_bytes(data[i + 1:i + 3], "big"), i + 3
        else:
            value, i = data[i], i + 1
        if value:
            us.append(round(value * 8192 / 269))
    return us


def cool24(node):
    """Prefers auto fan and no swing, whatever this file calls them."""
    while isinstance(node, dict):
        if "24" in node:
            return node["24"]
        keys = list(node)
        node = node[next((k for k in keys if "no swing" in k.lower()),
                    next((k for k in keys if k.lower() == "auto"), keys[0]))]
    return node


def read_back(signals):
    text = "\n".join(",".join(map(str, s)) for s in signals) + "\n"
    return subprocess.run([build / "gen", "--decode"], input=text, text=True,
                          capture_output=True, check=True).stdout.split("\n")[:len(signals)]


def frames(us):
    """Some remotes send several messages per key press; split at the long gaps."""
    out = [[]]
    for i, t in enumerate(us):
        out[-1].append(t)
        if i % 2 and t > 20000:
            out.append([])
    return [f for f in out if len(f) > 20]


codes, table = [], brand_table()
for line in (build / "generated.tsv").read_text().splitlines():
    protocol, model, hz, seen_on, seen_off, on, off = line.split("\t")
    if seen_on == "UNKNOWN":
        continue  # Fujitsu without a model: not a real signal.
    codes.append(dict(
        id=protocol + ("-" + model if model else ""), protocol=protocol,
        name=pretty(protocol) + (f" · {model}" if model else ""), brands=brands(protocol, table),
        hz=int(hz), checked=seen_on.endswith("/on/Cool/24"),
        on=[int(x) for x in on.split(",")], off=[int(x) for x in off.split(",")]))

for number, name in SMARTIR.items():
    data = json.loads((smartir / f"codes/climate/{number}.json").read_text())
    on, off = broadlink(cool24(data["commands"]["cool"])), broadlink(data["commands"]["off"])
    all_on, all_off = read_back(frames(on)), read_back(frames(off))
    print(f"smartir {number} {name}: on={all_on} off={all_off}")
    seen_on = next((s for s in all_on if s.endswith("/on/Cool/24")), all_on[0])
    codes.append(dict(id="smartir-" + number, protocol="smartir-" + number, name=name,
                      brands=[data["manufacturer"]], hz=38000,
                      checked=seen_on.endswith("/on/Cool/24"), on=on, off=off))
    if seen_on.split("/")[0] in LIKELY and LIKELY.index(seen_on.split("/")[0]) < 5:
        codes[-1]["protocol"] = seen_on.split("/")[0]  # Sits beside the format it uses.

rank = {p: i for i, p in enumerate(LIKELY)}
codes.sort(key=lambda c: rank.get(c["protocol"], len(rank) + (not c["checked"])))
for c in codes:
    c["round"], c["likely"] = 1, c["protocol"] in rank

# ---- Round 2 ----
KNOWN = {c["protocol"] for c in codes} | {"-", "UNKNOWN", ""}
# Brands that, like Daytek, resell other makers' units, and the makers behind them.
LIKELY2 = ["hp-hisense_aud", "KELON168", "hp-ZHJG01", "hp-ZHLT01", "hp-KY-26", "hp-r51m", "hp-airway", "hp-bgh", "Daitsu", "Erisson",
           "Bora", "TCL", "Hisense", "Chigo", "AUX", "Midea", "Chunlan", "Hyundai", "Hyndai", "Gree",
           "Hantech", "Airmet", "Lloyd", "Mistral", "Hokkaido", "Profio"]
HEATPUMP = {"hisense_aud": "Hisense AUD", "ZHJG01": "Chigo ZH/JG-01", "ZHLT01": "Chigo ZH/LT-01",
            "KY-26": "KY-26 remote", "ballu": "Ballu", "nibe": "Nibe", "olimpia": "Olimpia Splendid",
            "hyundai": "Hyundai", "ivt": "IVT", "fuego": "Fuego",
            "r51m": "Midea R51M", "airway": "Airway", "bgh": "BGH", "vaillant": "Vaillant"}


def spaces_as_bits(us):
    """A fingerprint that ignores timing jitter, to spot the same message twice."""
    gaps = sorted(t for t in us[1::2] if t < 3000)
    if not gaps:
        return tuple(us)
    cut = (gaps[len(gaps) // 10] + gaps[-1 - len(gaps) // 10]) / 2
    return (len(us) // 2, us[0] // 1500) + tuple(t > cut for t in us[3::2])


def add(id_, name, brand, hz, on, off, seen):
    """Keeps a signal only if it is sendable and its format is new to round 1."""
    if min(len(on), len(off)) < 30 or not 20_000 < max(sum(on), sum(off)) < 1_900_000:
        return
    formats = [s.split("/")[0] for s in seen]
    if any(f in KNOWN - {"-", "UNKNOWN", ""} for f in formats):
        return
    named = next((f for f in formats if f not in KNOWN), None)
    codes.append(dict(id=id_, name=name, brands=[brand], hz=hz, on=on, off=off, round=2,
                      checked=any(s.endswith("/on/Cool/24") for s in seen),
                      sort=next((i for i, k in enumerate(LIKELY2) if k in (id_, brand, named)), len(LIKELY2))))


candidates = []
for line in (build / "heatpumpir.tsv").read_text().splitlines():
    model, hz, on, off = line.split("\t")
    candidates.append(("hp-" + model, HEATPUMP.get(model, model.replace("_", " ").capitalize()),
                       HEATPUMP.get(model, model.split("_")[0].capitalize()).split()[0], int(hz),
                       [int(x) for x in on.split(",")], [int(x) for x in off.split(",")]))

for path in sorted((smartir / "codes/climate").glob("*.json")):
    if path.stem in SMARTIR:
        continue
    try:
        data = json.loads(path.read_text(encoding="utf-8-sig"))
        commands = data["commands"]
        on, off = cool24(commands["cool"]), cool24(commands["off"])
        if data["commandsEncoding"] == "Raw":
            on, off = ([abs(int(n)) for n in re.findall(r"-?\d+", s)] for s in (on, off))
        elif data["supportedController"] == "Broadlink":
            on, off = broadlink(on), broadlink(off)
        else:
            continue  # Vendor-packed formats.
    except (ValueError, KeyError, AssertionError, TypeError, IndexError):
        continue  # A handful of files are malformed or have no cool mode.
    model = str(data["supportedModels"][0]).strip()
    brand = data["manufacturer"].strip()
    candidates.append(("smartir-" + path.stem, brand + (f" · {model}" if model.lower() != "unknown" else ""),
                       brand, 38000, on, off))

for path in sorted((flipper / "ACs").rglob("*.ir")):
    signals = {}
    for block in path.read_text(errors="ignore").split("#"):
        name, data = re.search(r"name: *(.+)", block), re.search(r"data: *([\d ]+)", block)
        hz = re.search(r"frequency: *(\d+)", block)
        if name and data:
            signals[name[1].strip()] = (int(hz[1]) if hz else 38000, [int(x) for x in data[1].split()])
    if not signals:
        continue
    off = next((k for k in signals if re.search("off", k, re.I)), None)
    others = [k for k in signals if k != off]
    on = next((k for want in ("cool|cold", "24", r"\bon\b|power") for k in others if re.search(want, k, re.I)),
              others[0] if others else off)
    candidates.append(("flipper-" + path.stem, path.stem.replace("_", " "), path.parent.name,
                       signals[on][0], signals[on][1], signals[off or on][1]))


def padded(us):
    return us + [40000] if len(us) % 2 else us


parts, owners = [], []
for i, c in enumerate(candidates):
    for part in [c[4], *frames(c[4])]:
        parts.append(padded(part))
        owners.append(i)
seen_by = {}
for owner, text in zip(owners, read_back(parts)):
    seen_by.setdefault(owner, []).append(text)
for i, c in enumerate(candidates):
    add(*c, seen_by[i])
second = sorted((c for c in codes if c["round"] == 2), key=lambda c: c["sort"])
for c in second:
    c["likely"] = c.pop("sort") < len(LIKELY2)
codes = [c for c in codes if c["round"] == 1] + second

# ---- Round 3 ----
lines = subprocess.run([sys.executable, Path(__file__).with_name("mbo.py")], text=True,
                       capture_output=True, check=True).stdout.splitlines()
for line in lines:
    id_, name, hz, on, off = line.split("\t")
    on, off = ([int(x) for x in s.split(",")] for s in (on, off))
    seen_on, seen_off = read_back([padded(on), padded(off)])
    assert seen_on.endswith("/on/Cool/24") and "/off/" in seen_off, (id_, seen_on, seen_off)
    codes.append(dict(id=id_, name=name, brands=["MBO"], hz=hz, on=on, off=off, round=3, checked=True, likely=True))

result, seen = [], set()
for c in codes:
    # The silence after the last pulse carries nothing.
    for k in ("on", "off"):
        if len(c[k]) % 2 == 0:
            c[k].pop()
    exact = (tuple(c["on"]), tuple(c["off"]))
    signal = exact if c["round"] != 2 else spaces_as_bits(c["on"])
    if signal in seen:
        continue
    seen |= {exact, spaces_as_bits(c["on"])} if c["round"] == 2 else {exact}
    c.pop("protocol", None)
    result.append(c)
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text("[\n" + ",\n".join(json.dumps(c, ensure_ascii=False, separators=(",", ":")) for c in result) + "\n]\n")
for r in (1, 2, 3):
    print("round", r, sum(c["round"] == r for c in result), "codes,", sum(c["likely"] and c["round"] == r for c in result), "likely")
print(out.stat().st_size // 1024, "KB")
for i, c in enumerate(result, 1):
    if c["round"] > 1 or "-v" in sys.argv:
        print(i, c["id"], "|", c["name"], "|", "" if c["checked"] else "unread",
              "%d/%d ms" % (sum(c["on"]) / 1000, sum(c["off"]) / 1000), "LIKELY" if c["likely"] else "")
