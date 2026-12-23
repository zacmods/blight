#!/usr/bin/env python3
"""Fetches and compares balance-lab runs (.github/workflows/lab.yml).

  lab.py fetch RUN_ID DIR        download every finished job's log to DIR/<variant>__<seed>.log
  lab.py table DIR [DIR ...]     one row per variant: win rates, lengths, comebacks, armies, income
  lab.py trades DIR [VARIANT]    what each unit type killed per Starshard spent on it
"""
import collections, glob, json, math, os, re, statistics as st, subprocess, sys

REPO = "zacmods/blight"
PAIRS = [("HEARTH", "BLIGHT"), ("HEARTH", "NETHER"), ("BLIGHT", "NETHER")]
T = re.compile(r"LVB FULL t=(\d+)m (\w+) level (\d) \(.*?\) shards (-?\d+) earned (\d+) \| army (\d+) worth (\d+) \{(.*?)\} \| harvesters (\d+) \| "
               r"buildings (\d+) walls (\d+) \| research (\d+) \| super (.*?) \| pop (\d+) \| lost (\d+) units (\d+) walls \| score (\d+)")


def fetch(run, out):
    os.makedirs(out, exist_ok=True)
    page, jobs = 1, []
    while True:
        j = json.loads(subprocess.check_output(["gh", "api", f"repos/{REPO}/actions/runs/{run}/jobs?per_page=100&page={page}"]))["jobs"]
        jobs += j
        if len(j) < 100: break
        page += 1
    left = 0
    for j in jobs:
        if j["status"] != "completed": left += 1; continue
        path = f"{out}/{'__'.join(j['name'].split()[1:])}.log"
        if os.path.exists(path) and os.path.getsize(path) > 5000: continue
        with open(path, "wb") as f: subprocess.run(["gh", "api", f"repos/{REPO}/actions/jobs/{j['id']}/logs"], stdout=f)
        if j["conclusion"] != "success": print("job", j["name"], j["conclusion"])
    print(len(jobs) - left, "jobs fetched,", left, "still running")


def dic(s):
    return {k: float(v) for k, v in re.findall(r"(\w+)=(-?[\d.]+)", s)}


def load(path):
    """All finished games in one log."""
    games, g = [], None
    variant = os.path.basename(path).split("__")[0]
    for l in open(path, errors="ignore"):
        if "LVB " not in l or "grep" in l or "(lightvsblight)" not in l: continue
        l = l.split("(lightvsblight) ", 1)[1].rstrip()
        if l.startswith("LVB FULL GAME"): g = dict(variant=variant, path=path, n=int(l.split()[3]), t={}, end={}, events=[], waves=[])
        if g is None: continue
        m = T.match(l)
        if m:
            a = m.groups()
            g["t"].setdefault(int(a[0]), {})[a[1]] = dict(level=int(a[2]), shards=int(a[3]), earned=int(a[4]), army=int(a[5]), worth=int(a[6]), mix=dic(a[7]),
                harv=int(a[8]), bld=int(a[9]), res=int(a[11]), sup=a[12], pop=int(a[13]), lost=int(a[14]), score=int(a[16]))
            continue
        m = re.match(r"LVB EVENT t=(\d+)m(\d+)s (.*)", l)
        if m: g["events"].append((int(m[1]) + int(m[2]) / 60, m[3])); continue
        m = re.match(r"LVB FULL RESULT (\w+) vs (\w+): winner (\w+).*? after (\d+) minutes \((\d+) s", l)
        if m: g.update(sides=(m[1], m[2]), winner=m[3], min=int(m[4]), wall=int(m[5])); games.append(g); continue
        m = re.match(r"LVB FULL END (\w+) (\w+):?(.*)", l)
        if m:
            e = g["end"].setdefault(m[1], {})
            if m[2] == "earned":
                e["earned"] = dic(m[3].split(" from ")[0]); e["spent"] = dic(m[3].split("spent")[1])
            elif m[2] == "trained": e["trained"] = dic(m[3])
            elif m[2] == "trades":
                p = m[3].split(";")
                e["killvalue"], e["lost"], e["dealt"], e["razed"] = (dic(x) for x in p[:4])
    return games


def games(dirs):
    """Games under 4 minutes are bad maps (a base that couldn't start), not balance: they're counted apart."""
    G = [g for d in dirs for p in sorted(glob.glob(f"{d}/*.log")) for g in load(p)]
    bad = [g for g in G if g["min"] < 4]
    if bad: print(len(bad), "games under 4 minutes left out:", collections.Counter((g["path"].split("__")[-1], g["n"]) for g in bad))
    return [g for g in G if g["min"] >= 4]


def comeback(g):
    """How far behind (own score / enemy score) the winner was at its worst after minute 5."""
    if g["winner"] not in g["sides"]: return None
    w = g["winner"]; o = [s for s in g["sides"] if s != w][0]
    r = [d[w]["score"] / max(1, d[o]["score"]) for t, d in g["t"].items() if t >= 5 and len(d) == 2]
    return min(r) if r else None


def table(dirs):
    by = collections.defaultdict(list)
    for g in games(dirs): by[g["variant"]].append(g)
    print(f"{'variant':14}{'n':>4} | " + " | ".join(f"{a[0]}-{b[0]} {a.lower()} wins" for a, b in PAIRS) + " | overall H/B/N   | min avg (10%-90%) | comeback | peak army | tilt")
    for v, G in by.items():
        cells, overall, tilt = [], collections.Counter(), []
        played = collections.Counter()
        for a, b in PAIRS:
            P = [g for g in G if g["sides"] == (a, b)]
            w = sum(g["winner"] == a for g in P); n = sum(g["winner"] in (a, b) for g in P)
            cells.append(f"{100 * w / n if n else 0:3.0f}% of {n:<3} ({st.mean([g['min'] for g in P]) if P else 0:2.0f}m)")
            overall[a] += w; overall[b] += n - w; played[a] += n; played[b] += n
            if n: tilt.append(abs(w / n - 0.5))
        mins = sorted(g["min"] for g in G)
        cb = [c for c in map(comeback, G) if c is not None]
        peak = [max(d[s]["army"] for d in g["t"].values() if s in d) for g in G for s in g["sides"] if g["t"]]
        print(f"{v:14}{len(G):>4} | " + " | ".join(cells) + " | " + "/".join(f"{100 * overall[s] / max(1, played[s]):.0f}" for s in ("HEARTH", "BLIGHT", "NETHER")).ljust(15)
              + f" | {st.mean(mins):4.0f} ({mins[len(mins) // 10]}-{mins[-1 - len(mins) // 10]})".ljust(20)
              + f" | {100 * sum(c < 0.75 for c in cb) / max(1, len(cb)):4.0f}%   | {st.mean(peak):6.0f}    | {100 * st.mean(tilt) if tilt else 0:.0f}")
    print("comeback = share of games won by a side whose score was once under 75% of the enemy's after minute 5; tilt = average distance of the three win rates from 50%")


def trades(dirs, variant=None):
    src = open(os.path.join(os.path.dirname(__file__), "../../src/main/java/com/lightvsblight/game/UnitType.java")).read()
    cost = {m[1]: int(m[2]) for m in re.finditer(r"\n\t([A-Z_]+)\(Side\.\w+, \"[^\"]+\", \(\) -> EntityTypes\.\w+, [\w.]+, (\d+),", src)}
    kv, lost, trained, razed = (collections.defaultdict(float) for _ in range(4))
    n = 0
    for g in games(dirs):
        if variant and g["variant"] != variant: continue
        n += 1
        for s, e in g["end"].items():
            foe = [x for x in g["sides"] if x != s][0]
            for src_, dst in ((e.get("killvalue", {}), kv), (e.get("lost", {}), lost), (e.get("trained", {}), trained), (e.get("razed", {}), razed)):
                for u, x in src_.items(): dst[(s, u, foe)] += x
    units = sorted({(s, u) for s, u, _ in list(trained) + list(kv)})
    print(n, "games. Killed value per Starshard lost, against each enemy; damage to buildings per Starshard lost")
    for s, u in units:
        c = cost.get(u, 0)
        row = []
        for foe in ("HEARTH", "BLIGHT", "NETHER"):
            if foe == s: continue
            k, l = kv[(s, u, foe)], lost[(s, u, foe)] * c
            row.append(f"vs {foe[0]} {f'{k / l:5.2f}' if l else ('  inf' if k else '    -')} (trained {trained[(s, u, foe)] / max(1, n / 3):4.1f}/game)")
        L = sum(lost[(s, u, f)] for f in ("HEARTH", "BLIGHT", "NETHER")) * c
        R = sum(razed[(s, u, f)] for f in ("HEARTH", "BLIGHT", "NETHER"))
        print(f"{s:7}{u:18} {c:5} | " + " | ".join(row) + f" | razed {R / L if L else 0:5.1f}" + (f" | tower kills {sum(kv[(s, u, f)] for f in ('HEARTH', 'BLIGHT', 'NETHER')) / max(1, n):.0f}/game" if u == "TOWER" else ""))


if __name__ == "__main__":
    cmd, args = sys.argv[1], sys.argv[2:]
    if cmd == "fetch": fetch(*args)
    elif cmd == "table": table(args)
    elif cmd == "trades": trades(args[:1], args[1] if len(args) > 1 else None)
