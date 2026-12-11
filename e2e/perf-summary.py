#!/usr/bin/env python3
"""Turn the CSV of e2e/perf.sh into one JSON line: the seconds of every push, by shape and scenario, and the run's
metadata. CI appends the line of each run on main to history.jsonl on the perf-data branch, which
docs/performance.html charts.

    python3 -I e2e/perf-summary.py bitbucket-dc-9/target/perf.csv >> history.jsonl

Metadata comes from the environment: GITHUB_SHA, GITHUB_RUN_ID, BITBUCKET_VERSION.
"""
import csv
import json
import os
import sys
from datetime import datetime, timezone


def cpu():
    try:
        with open("/proc/cpuinfo") as f:
            model = next(line.split(":", 1)[1].strip() for line in f if line.startswith("model name"))
    except (OSError, StopIteration):
        model = "unknown CPU"
    return f"{model}, {os.cpu_count()} CPUs"


def summarize(rows):
    results, problems, rounds = {}, 0, 0
    for row in rows:
        results.setdefault(row["shape"], {}).setdefault(row["scenario"], []).append(float(row["seconds"]))
        rounds = max(rounds, int(row["round"]))
        if row["exit"] != "0" or row["limit_reached"] != "0" or row["reported_lines"] != "0":
            problems += 1
    return {
        "date": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "commit": os.environ.get("GITHUB_SHA", ""),
        "run": os.environ.get("GITHUB_RUN_ID", ""),
        "bitbucket": os.environ.get("BITBUCKET_VERSION", ""),
        "cpu": cpu(),
        "rounds": rounds,
        "problems": problems,
        "results": results,
    }


if __name__ == "__main__":
    with open(sys.argv[1], newline="") as f:
        print(json.dumps(summarize(csv.DictReader(f)), separators=(",", ":")))
