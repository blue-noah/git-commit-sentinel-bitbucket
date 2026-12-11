#!/usr/bin/env python3
"""Turn the CSV of e2e/load.sh into one JSON line: for each number of developers and each scenario, the push times
(median, 95th percentile, max), the pushes per second, the pushes that failed and those a hook reported on, and the
run's metadata. CI appends the line of each run on main to load.jsonl on the perf-data branch, which
docs/concurrency.html charts.

    python3 -I e2e/load-summary.py bitbucket-dc-9/target/load.csv >> load.jsonl

Metadata comes from the environment: GITHUB_SHA, GITHUB_RUN_ID, BITBUCKET_VERSION, SHAPE, REPOS.
"""
import csv
import json
import os
import statistics
import sys
from collections import Counter, defaultdict
from datetime import datetime, timezone


def cpu():
    try:
        with open("/proc/cpuinfo") as f:
            model = next(line.split(":", 1)[1].strip() for line in f if line.startswith("model name"))
    except (OSError, StopIteration):
        model = "unknown CPU"
    return f"{model}, {os.cpu_count()} CPUs"


def percentile(values, fraction):
    ordered = sorted(values)
    return ordered[round(fraction * (len(ordered) - 1))]


def stats(rows):
    seconds = [float(r["seconds"]) for r in rows]
    first = min(float(r["started"]) for r in rows)
    last = max(float(r["started"]) + float(r["seconds"]) for r in rows)
    return {
        "pushes": len(rows),
        "p50": round(statistics.median(seconds), 3),
        "p95": round(percentile(seconds, 0.95), 3),
        "max": round(max(seconds), 3),
        "rate": round(len(rows) / (last - first), 2),
        "failed": sum(r["exit"] != "0" for r in rows),
        "failures": dict(Counter(r["failure"] for r in rows if r["exit"] != "0")),
        "reported": sum(r["reported_lines"] != "0" for r in rows),
    }


def summarize(rows):
    waves = defaultdict(list)
    for row in rows:
        waves[row["users"], row["scenario"]].append(row)
    results = {}
    for (users, scenario), wave in sorted(waves.items(), key=lambda item: int(item[0][0])):
        results.setdefault(users, {})[scenario] = stats(wave)
    return {
        "date": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "commit": os.environ.get("GITHUB_SHA", ""),
        "run": os.environ.get("GITHUB_RUN_ID", ""),
        "bitbucket": os.environ.get("BITBUCKET_VERSION", ""),
        "cpu": cpu(),
        "shape": os.environ.get("SHAPE", ""),
        "repos": os.environ.get("REPOS", ""),
        "pushes_per_developer": max(int(r["push"]) for r in rows),
        "results": results,
    }


if __name__ == "__main__":
    with open(sys.argv[1], newline="") as f:
        print(json.dumps(summarize(list(csv.DictReader(f))), separators=(",", ":")))
