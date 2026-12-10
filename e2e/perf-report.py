#!/usr/bin/env python3
"""Turn the CSV of e2e/perf.sh into the result tables of docs/performance.html.

    python3 -I e2e/perf-report.py RESULTS.csv docs/performance.html

Replaces what lies between <!-- results:begin --> and <!-- results:end --> in the page; the rest is written by hand.
"""
import csv
import html
import statistics
import sys
from collections import defaultdict

HOOK_SCENARIOS = ["none", "messages", "files", "both"]
LABELS = {
    "none": "No hook",
    "messages": "Commit messages hook",
    "files": "Files hook",
    "both": "Both hooks",
    "files-paths": "Files hook, paths only (file-size and binary off)",
    "files-paths-size": "Files hook, paths and size (binary off)",
    "files-paths-head": "Files hook, paths and first bytes (file-size off)",
}
BEGIN, END = "<!-- results:begin -->", "<!-- results:end -->"


def read(path):
    times = defaultdict(list)
    anomalies = []
    with open(path, newline="") as f:
        for row in csv.DictReader(f):
            key = (row["shape"], row["scenario"])
            times[key].append(float(row["seconds"]))
            if row["exit"] != "0" or row["limit_reached"] != "0" or row["reported_lines"] != "0":
                anomalies.append(row)
    return times, anomalies


def shape_order(times):
    shapes = {shape for shape, _ in times}
    return sorted(shapes, key=lambda s: (int(s.split("x")[0]) * int(s.split("x")[1]), int(s.split("x")[0])))


def describe(shape):
    commits, files = (int(n) for n in shape.split("x"))
    total = commits * files
    return f"{commits} commit{'s' if commits > 1 else ''} × {files:,} file{'s' if files > 1 else ''} ({total:,} file{'s' if total > 1 else ''})"


def seconds(value):
    return f"{value:.1f}" if value >= 10 else f"{value:.2f}"


def versus(median, baseline):
    added = median - baseline
    return f"{'+' if added >= 0 else '−'}{seconds(abs(added))} s (×{median / baseline:.1f})"


def matrix(times, shapes):
    head = "".join(f"<th>{LABELS[s]}</th>" for s in HOOK_SCENARIOS)
    rows = []
    for shape in shapes:
        baseline = statistics.median(times[(shape, "none")])
        cells = [f"<td>{seconds(baseline)} s</td>"]
        for scenario in HOOK_SCENARIOS[1:]:
            median = statistics.median(times[(shape, scenario)])
            cells.append(f"<td>{seconds(median)} s<br><small>{versus(median, baseline)}</small></td>")
        rows.append(f"<tr><th>{describe(shape)}</th>{''.join(cells)}</tr>")
    return f"""<table class="matrix">
    <tr><th>Push</th>{head}</tr>
    {chr(10).join('    ' + r for r in rows).strip()}
  </table>"""


def details(times, shapes):
    out = []
    for shape in shapes:
        baseline = statistics.median(times[(shape, "none")])
        rows = []
        for scenario in LABELS:
            values = times.get((shape, scenario))
            if not values:
                continue
            median = statistics.median(values)
            spread = statistics.stdev(values) if len(values) > 1 else 0.0
            compared = "baseline" if scenario == "none" else versus(median, baseline)
            rows.append(
                f"<tr><td>{html.escape(LABELS[scenario])}</td><td>{seconds(median)}</td>"
                f"<td>{seconds(min(values))} – {seconds(max(values))}</td><td>{seconds(spread)}</td>"
                f"<td>{len(values)}</td><td>{compared}</td></tr>"
            )
        out.append(f"""<h3>{describe(shape)}</h3>
  <table>
    <tr><th>Scenario</th><th>Median (s)</th><th>Min – max (s)</th><th>Std dev (s)</th><th>Runs</th><th>Versus no hook</th></tr>
    {chr(10).join('    ' + r for r in rows).strip()}
  </table>""")
    return "\n  ".join(out)


def main(results, page):
    times, anomalies = read(results)
    shapes = shape_order(times)
    runs = max(len(v) for v in times.values())
    note = (
        "<p>Every push was accepted, no limit was reached and no file or message was reported.</p>"
        if not anomalies
        else f"<p><strong>{len(anomalies)} pushes did not end as expected</strong>: see the raw data.</p>"
    )
    block = f"""{BEGIN}
  <p>Median of {runs} runs per cell, in seconds, measured by the git client from the start of the push to its end.
    Below each median: the time added to the push without any hook, and the ratio between the two.</p>
  {matrix(times, shapes)}
  {note}
  <h2>Every scenario, in detail</h2>
  {details(times, shapes)}
  {END}"""
    with open(page) as f:
        text = f.read()
    start, end = text.index(BEGIN), text.index(END) + len(END)
    with open(page, "w") as f:
        f.write(text[:start] + block + text[end:])


if __name__ == "__main__":
    main(*sys.argv[1:3])
