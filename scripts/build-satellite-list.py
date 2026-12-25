#!/usr/bin/env python3
"""Turns a "db15S" receiver channel list (Ghost and similar satellite receivers)
into src/data/satellite.json, the order and categories of Live TV -> Satellite.

    python3 -I scripts/build-satellite-list.py db.bin

File: 0xC78-byte header, then 92-byte records: flag, kind (1 TV, 2 radio),
name (0x02 = ISO 8859-6), and at +44 four u16: transponder, service id,
transport stream id, original network id. Those last three identify a channel
on any receiver, so they are matched with the TV's own scan.
"""
import json, re, struct, sys

d = open(sys.argv[1], "rb").read()
assert d[:4] == b"db15", "not a db15 list"
_, _, n_tv, n_radio = struct.unpack("<4I", d[4:20])
BASE = len(d) - (n_tv + n_radio) * 92

LETTERS = {"RT", "DW", "TRT", "BBC", "CNN", "GB", "MBC", "NTV", "CN", "AVA"}
FIX = {"MBC تو": "MBC 2", "المج 3 د": "المجد 3", "الد لتا": "الدلتا", "الشا رقة": "الشارقة", "الأنبا ر": "الأنبار", "ليبيا الحد ث": "ليبيا الحدث",
       "ليبيا الإفتا ء": "ليبيا الإفتاء", "نيو دراا 1": "نيو دراما 1", "عين الدرما": "عين الدراما", "م ب س مصردراما": "إم بى سى مصر دراما",
       "الجزيرالوثائقيه": "الجزيرة الوثائقية", "طيورالجنة": "طيور الجنة", "بغ شمس داد": "شمس بغداد", "ك وار رد": "وار كرد"}

def clean(raw):
    b = raw.split(b"\0")[0]
    if b[:1] == b"\2":
        b = b[1:]
    s = b.decode("iso8859_6", "replace").replace("ـ", "")
    s = re.sub(r"[()/~;]", " ", s)
    if not re.search("[\u0600-\u06ff]", s):
        return " ".join(s.split())
    out, tail, head = [], [], []
    for w in s.split():
        if re.search("[\u0600-\u06ff]", w):
            # The lists hide digits and logos' letters inside the Arabic word: "س3ى" is "سى 3".
            tail += re.findall(r"\d+", w)
            head += [x.upper() for x in re.findall(r"[A-Za-z]+", w) if x.upper() in LETTERS]
            w = re.sub("[^\u0600-\u06ff]", "", w)
        if w:
            out.append(w)
    return " ".join(dict.fromkeys(head)) + (" " if head else "") + " ".join(out + tail)

A = lambda a, b: set(range(a, b + 1))
# Positions (from 1) in the hand-sorted list -> categories.
RANGES = {
    "quran": A(1, 18) | {277} | A(626, 634) | A(714, 722),
    "education": A(19, 22),
    "kids": A(23, 36),
    "docs": A(37, 40) | A(269, 276) | A(278, 280),
    "egypt": A(41, 57) | {59, 61} | A(63, 67) | A(69, 70) | A(209, 214) | A(282, 286) | A(289, 298) | {178},
    "ent": {73, 74, 55, 56} | A(160, 178) | A(24, 24),
    "series": {58, 60, 62, 65, 68, 71, 75, 80} | A(81, 111) | A(116, 149) | {154} | A(156, 169),
    "foreign_series": {76, 77, 150, 151, 152, 153, 155},
    "movies": A(179, 206) | {208},
    "foreign_movies": {78, 79, 207} | A(215, 221),
    "cooking": A(222, 225),
    "sports": A(226, 268),
    "news": {52, 281, 287, 288} | A(299, 340) | A(342, 366),
    "music": A(367, 380) | {384},
    "lifestyle": {381, 382, 385},
    "gulf": A(486, 511) | A(526, 529) | A(536, 539) | A(544, 546) | A(576, 577) | {221},
    "iraq": {72} | A(112, 115) | A(422, 458) | {709},
    "levant": {383} | A(530, 533) | A(547, 575),
    "nafrica": A(386, 421) | A(534, 535) | A(540, 543),
    "yemen": A(459, 485) | {692},
    "sudan": A(512, 525),
    "kurdish": A(595, 625),
    "world": A(578, 590) | A(592, 594) | {688},
}
COUNTRY = [(486, 496, "ae"), (497, 511, "sa"), (526, 529, "qa"), (536, 539, "kw"), (544, 546, "om"), (576, 577, "bh"), (422, 458, "iq"), (112, 115, "iq"), (530, 533, "jo"),
           (547, 547, "lb"), (548, 559, "sy"), (560, 575, "ps"), (386, 395, "dz"), (397, 403, "dz"), (407, 421, "ly"), (534, 535, "tn"), (540, 543, "ma"), (459, 485, "ye"), (512, 525, "sd"),
           (41, 71, "eg"), (209, 214, "eg"), (282, 298, "eg")]
RELIGIOUS = re.compile(r"quran|imam|karbala|mahdi|\bdua\b|hujja|kawthar|kafel|thaqalayn|hussainia|marjae|baneen|sirat", re.I)
JUNK = re.compile(r"\btest\b|promo|demo loop|sat tv mb|\bchannel$|^eutelsat|^mowagahat|^radio_?$|abowaled|مصراوى|امجد|البدوى|خالد على|المنصوره|محترفين|أبو وليد|2026|إعلان", re.I)

out, seen = [], set()
for i in range(n_tv + n_radio):
    r = d[BASE + i * 92 : BASE + i * 92 + 92]
    name = clean(r[2:44])
    name = FIX.get(name, name)
    _, sid, ts, on = struct.unpack("<4H", r[44:52])
    if not name or "\ufffd" in name or JUNK.search(name) or (sid, ts, on) in seen:
        continue
    seen.add((sid, ts, on))
    p = i + 1
    if r[1] == 2:
        out.append([sid, ts, on, name, ["radio"], ""])
        continue
    cats = [c for c, s in RANGES.items() if p in s]
    if p >= 641 and RELIGIOUS.search(name):
        cats = ["quran"]
    cc = next((c for a, b, c in COUNTRY if a <= p <= b), "")
    out.append([sid, ts, on, name, cats or ["other"], cc])

with open("src/data/satellite.json", "w") as f:
    f.write("[\n" + ",\n".join(json.dumps(x, ensure_ascii=False, separators=(",", ":")) for x in out) + "\n]\n")
print(len(out), "channels")
