"""Capture one verified Kiwami interaction or compare saved presentation histories."""

import argparse
import json
import math
from pathlib import Path
import shlex

from kiwami_benchmark import home_focused, shell
from kiwami_panel import timestamps

PACKAGE = "nox.kiwami"


def intervals(record):
    times = record["rel"]
    hz = record["hz"]
    if not times or not math.isfinite(hz) or hz <= 0 or times[0] > -600 or times[-1] < 800:
        raise ValueError("Incomplete presentation window or invalid refresh rate")
    if any(not math.isfinite(t) for t in times) or any(a >= b for a, b in zip(times, times[1:])):
        raise ValueError("Invalid display timestamps")
    return [b - a for a, b in zip(times, times[1:]) if -600 <= b <= 800]


def summary(records):
    if not records or len({r["hz"] for r in records}) != 1 or len({r["kind"] for r in records}) != 1:
        raise ValueError("Select a single action at a single refresh rate")
    hz = records[0]["hz"]
    trials = [intervals(r) for r in records]
    if any(not gaps for gaps in trials):
        raise ValueError("No intervals in window")
    gaps = sorted(g for trial in trials for g in trial)
    slow = sum(g > 1500 / hz for g in gaps)
    return dict(hz=hz, trials=len(records), intervals=len(gaps), long_gaps=slow,
                long_percent=round(100 * slow / len(gaps), 2),
                p95_ms=round(gaps[math.ceil(.95 * len(gaps)) - 1], 2),
                peak_ms=round(gaps[-1], 2), per_trial_ms=[round(max(t), 2) for t in trials])


def compare(records, baseline):
    if [(r["kind"], r["hz"]) for r in records] != [(r["kind"], r["hz"]) for r in baseline]:
        raise ValueError("Action sequence and display rate must match")
    result = {}
    for kind in dict.fromkeys(r["kind"] for r in records):
        before = [r for r in baseline if r["kind"] == kind]
        after = [r for r in records if r["kind"] == kind]
        groups = {"all": slice(None)}
        if len(after) >= 10:
            groups.update(first_three=slice(3), eighth_to_tenth=slice(7, 10))
        result[kind] = {name: dict(baseline=summary(before[part]), candidate=summary(after[part]))
                        for name, part in groups.items()}
    return result


def capture(kind, action):
    layers = [s for s in shell("dumpsys", "SurfaceFlinger", "--list").splitlines()
              if PACKAGE + "/" in s and "MainActivity" in s and "SurfaceView" not in s]
    if len(layers) != 1 or not home_focused(PACKAGE):
        raise ValueError("Verify the intended Kiwami MainActivity target on the unlocked phone")
    command = "dumpsys SurfaceFlinger --latency " + shlex.quote(layers[0])
    raw = shell(f"dumpsys gfxinfo {PACKAGE} reset >/dev/null; {command}; echo BEFORE; "
                f"{action}; echo INPUT; {command}; echo AFTER; sleep 0.88; {command}")
    pre, tail = raw.split("BEFORE\n")
    mid, post = tail.split("INPUT\n")[1].split("AFTER\n")
    rates = [int(x.splitlines()[0]) for x in (pre, mid, post)]
    anchor, frames = timestamps(mid), timestamps(post)
    if len(set(rates)) != 1 or rates[0] <= 0 or not anchor or anchor[-1] not in frames or not home_focused(PACKAGE):
        raise ValueError("Lost window, changed display rate or missing timestamps")
    record = dict(kind=kind, hz=round(1e9 / rates[0]),
                  rel=[round((t - anchor[-1]) / 1e6, 3) for t in frames])
    summary([record])
    return record


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("file", type=Path, help="Private JSON series outside the repository")
    parser.add_argument("--kind", help="Action label matching the baseline")
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--baseline", type=Path, help="Offline comparison, no ADB interaction")
    group.add_argument("--tap", type=int, nargs=2)
    group.add_argument("--back", action="store_true")
    group.add_argument("--swipe", type=int, nargs=5, metavar=("X", "Y", "END_X", "END_Y", "MS"))
    group.add_argument("--idle", action="store_true")
    args = parser.parse_args()
    records = json.loads(args.file.read_text()) if args.file.exists() else []
    if args.baseline:
        if not records:
            parser.error("No candidate samples")
        print(json.dumps(compare(records, json.loads(args.baseline.read_text())), indent=2))
        return
    if not args.kind or Path(__file__).resolve().parents[1] in args.file.resolve().parents:
        parser.error("Supply an action label and a private output path outside the checkout")
    if not isinstance(records, list) or any(set(r) != {"kind", "hz", "rel"} for r in records):
        parser.error("Use a new file or a compatible candidate series")
    if args.tap:
        action = "input tap " + " ".join(map(str, args.tap))
    elif args.swipe:
        action = "input swipe " + " ".join(map(str, args.swipe))
    else:
        action = "input keyevent 4" if args.back else "sleep 0.4"
    record = capture(args.kind, action)
    records.append(record)
    args.file.write_text(json.dumps(records))
    print(json.dumps(summary([record])))


if __name__ == "__main__":
    main()
