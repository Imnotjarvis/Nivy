"""Prints a SARIF file's findings the way the Security tab ranks them, so a CodeQL job's log
shows them too, and fails when one is serious: critical or high. CodeQL's own steps only report
them, and a pull request with one could merge. A false alarm passes once
config/codeql/false-alarms.txt says why it is one.
Usage: listSarifFindings.py results.sarif [more.sarif ...]
"""
import json
import pathlib
import sys

FALSE_ALARMS = pathlib.Path("config/codeql/false-alarms.txt")
ORDER = ["critical", "high", "medium", "low", "error", "warning", "recommendation", "note"]
SERIOUS = ("critical", "high")


def severity(rule):
    props = rule.get("properties", {})
    score = props.get("security-severity")
    if score is not None:
        s = float(score)
        return "critical" if s >= 9 else "high" if s >= 7 else "medium" if s >= 4 else "low"
    return props.get("problem.severity") or rule.get("defaultConfiguration", {}).get("level", "?")


def false_alarms():
    """The reason each accepted finding is a false alarm, by its rule and file."""
    reasons = {}
    for line in FALSE_ALARMS.read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.startswith("#"):
            try:
                rule_id, file, reason = line.split(maxsplit=2)
            except ValueError:
                sys.exit(f"::error::{FALSE_ALARMS}: a rule, a file and a reason, not \"{line}\"")
            reasons[rule_id, file] = reason
    return reasons


reasons = false_alarms()
serious = []
for path in sys.argv[1:]:
    for run in json.load(open(path, encoding="utf-8")).get("runs", []):
        tool = run["tool"]
        rules = {r["id"]: r for c in [tool["driver"], *tool.get("extensions", [])]
                 for r in c.get("rules", [])}
        found = []
        for res in run.get("results", []):
            rule_id = res.get("ruleId") or res.get("rule", {}).get("id")
            loc = (res.get("locations") or [{}])[0].get("physicalLocation", {})
            found.append((
                severity(rules.get(rule_id, {})), rule_id,
                loc.get("artifactLocation", {}).get("uri", "?"),
                loc.get("region", {}).get("startLine", "?"),
                res.get("message", {}).get("text", "").replace("\n", " "),
            ))
        found.sort(key=lambda f: ORDER.index(f[0]) if f[0] in ORDER else len(ORDER))
        print(f"{path}: {len(found)} finding(s)")
        for sev, rule_id, file, line, message in found:
            print(f"  [{sev}] {rule_id} {file}:{line}: {message}")
            if sev not in SERIOUS:
                continue
            if (rule_id, file) in reasons:
                print(f"    A false alarm: {reasons[rule_id, file]}")
            else:
                serious.append(f"[{sev}] {rule_id} {file}:{line}")

for finding in serious:
    print(f"::error::{finding}: fix it, or if it's a false alarm say why in {FALSE_ALARMS}")
sys.exit(1 if serious else 0)
