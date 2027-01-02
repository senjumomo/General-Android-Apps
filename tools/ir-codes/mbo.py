#!/usr/bin/env python3
"""Signals for AC remotes of MBO (Guangdong MBO Refrigeration), which makes the
Daytek DY-12H3A-1C. Prints one line per format, like gen.cpp:
id, name, Hz, on/cool/24°C/auto fan, off.

The state bytes and timings were worked out from the eight MBO entries of
https://github.com/ysard/mi_remote_database (AGPL-3.0, not included here).
Numbers in the ids are that database's. Entry 9377 is left out: it sends the
same bytes as 5680 with the same timings to within 2%.
"""


def byte_sum(state):
    return state + [sum(state) & 0xFF]


def nibble_sum(state):
    return state + [sum((b >> 4) + (b & 15) for b in state) & 0xFF]


def wave(state, lead, zero, one, tail=()):
    """Low bit first; the mark that ends the last bit, then an optional tail."""
    bits = [one if b >> i & 1 else zero for b in state for i in range(8)]
    return [*lead, *(t for bit in bits for t in bit), one[0], *tail]


def tcl(power, flags):
    return byte_sum([0x23, 0xCB, 0x26, 1, 0, 0x20 | power << 2, 3, 31 - 24, flags, 0, 0, 0, 0])


def aux(power):
    return byte_sum([0xC3, (24 - 8) << 3, 0xE0, 0, 0xA0, 0, 0x20, 0, 0, power << 5, 0, 5])


def chigo(settings, last):
    """Every byte is followed or preceded by its complement."""
    pairs = [0x00, 0x00, 0x00, settings, 0x20 | 24 - 16, last]
    return [x for b in pairs for x in (b ^ 0xFF, b)]


def mirage(fifth):
    return nibble_sum([0x56, 0x5C + 24, 0, 0, 0x20, fifth] + [0] * 8)


FORMATS = [
    ("11842", "TCL type, ECO and light keys", 37900, tcl(1, 0x40), tcl(0, 0x40),
     ((3100, 1640), (450, 410), (450, 1110))),
    ("2807", "TCL type", 38000, tcl(1, 0x38), tcl(0, 0x38), ((3660, 1800), (400, 400), (400, 1400))),
    ("5680", "AUX type", 38000, aux(1), aux(0), ((9000, 4500), (560, 560), (569, 1680))),
    ("3232", "Chigo type", 38000, chigo(0x0A, 0xD5), chigo(0x18, 0xD5),
     ((6000, 7400), (560, 560), (560, 1680), (7400, 560))),
    ("8120", "Chigo type, newer", 38000, chigo(0x0A, 0x55), chigo(0x04, 0x55),
     ((6000, 7400), (520, 580), (520, 1620), (7400, 520))),
    ("5277", "Mirage type", 38000, mirage(0x01), mirage(0xC0), ((8392, 4211), (549, 549), (549, 1622))),
    ("7903", "Mirage type, older", 38000, mirage(0x00), mirage(0xC0), ((8400, 4200), (530, 530), (550, 1550))),
]

if __name__ == "__main__":
    import sys
    for number, name, hz, on, off, timing in FORMATS:
        if "-v" in sys.argv:
            print(number, bytes(on).hex(" "), "|", bytes(off).hex(" "), file=sys.stderr)
        print(f"mbo-{number}", f"MBO · {name}", hz,
              *(",".join(map(str, wave(s, *timing))) for s in (on, off)), sep="\t")
