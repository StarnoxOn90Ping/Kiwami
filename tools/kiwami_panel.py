"""Time one explicitly targeted Home tap on an unlocked test device.

Run kiwami_panel.py X Y after verifying a safe list or details target.
Return Home manually between trials. No force stop or storage changes.
"""
import argparse
import json
import math
import shlex
import time

from kiwami_benchmark import home_focused, shell


def timestamps(raw):
    result = set()
    for line in raw.splitlines():
        fields = line.split()
        if len(fields) == 3 and fields[1].isdigit():
            actual = int(fields[1])
            if 0 < actual < 2**62:
                result.add(actual)
    return sorted(result)


def metrics(times, hz, duration_ms=560):
    if not times or not math.isfinite(hz) or hz <= 0:
        raise ValueError("Missing presentations or invalid display rate")
    end = times[0] + duration_ms * 1_000_000
    gaps = sorted((b - a) / 1e6 for a, b in zip(times, times[1:]) if b <= end)
    if not gaps:
        raise ValueError("Insufficient presentations in the animation window")
    return dict(intervals=len(gaps), over_budget=sum(g > 1500 / hz for g in gaps),
                p95_ms=round(gaps[math.ceil(len(gaps) * .95) - 1], 2),
                max_ms=round(gaps[-1], 2), span_ms=round(sum(gaps), 2))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("x", type=int)
    parser.add_argument("y", type=int)
    args = parser.parse_args()
    pkg = "nox.kiwami"
    layers = [line for line in shell("dumpsys", "SurfaceFlinger", "--list").splitlines()
              if pkg + "/" in line and "MainActivity" in line and "SurfaceView" not in line]
    if len(layers) != 1 or min(args.x, args.y) < 0:
        parser.error("Expected one Kiwami MainActivity layer and valid tap coordinates")
    command = "dumpsys SurfaceFlinger --latency " + shlex.quote(layers[0])
    if not home_focused(pkg):
        parser.error("Kiwami MainActivity must be focused")
    raw = shell(command)
    before = timestamps(raw)
    period = int(raw.splitlines()[0])
    if not before or period <= 0:
        parser.error("Presentation timestamps unavailable")
    shell("input", "tap", args.x, args.y)
    time.sleep(.82)
    after = shell(command)
    times = timestamps(after)
    if before[-1] not in times or int(after.splitlines()[0]) != period or not home_focused(pkg):
        parser.error("Window, frame buffer or display rate changed. Discard this trial.")
    hz = round(1e9 / period)
    print(json.dumps(dict(hz=hz, **metrics([t for t in times if t > before[-1]], hz))))


if __name__ == "__main__":
    main()
