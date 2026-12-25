#!/usr/bin/env python3
"""Builds the app's code list from generated.tsv plus a few SmartIR recordings.

Usage: make_asset.py <build dir> <IRremoteESP8266 checkout> <SmartIR checkout> <out.json>
"""
import base64, json, re, subprocess, sys
from pathlib import Path

build, lib, smartir, out = map(Path, sys.argv[1:5])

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
result, seen = [], set()
for c in codes:
    # The silence after the last pulse carries nothing.
    for k in ("on", "off"):
        if len(c[k]) % 2 == 0:
            c[k].pop()
    signal = (tuple(c["on"]), tuple(c["off"]))
    if signal in seen:
        continue
    seen.add(signal)
    c["likely"] = c.pop("protocol") in rank
    result.append(c)
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text("[\n" + ",\n".join(json.dumps(c, ensure_ascii=False, separators=(",", ":")) for c in result) + "\n]\n")
print(len(result), "codes,", sum(c["likely"] for c in result), "likely,", out.stat().st_size // 1024, "KB")
for i, c in enumerate(result, 1):
    print(i, c["id"], "|", c["name"], "|", ", ".join(c["brands"][:6]), "|", "" if c["checked"] else "UNCHECKED",
          "%d/%d ms" % (sum(c["on"]) / 1000, sum(c["off"]) / 1000), "LIKELY" if c["likely"] else "")
