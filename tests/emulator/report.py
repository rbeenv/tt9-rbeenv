#!/usr/bin/env python3
"""results.json and summary.md. As a program it joins the results of several suites run in parallel:
report.py <folder with one folder per suite> <output folder>"""
import json
import shutil
import sys
from pathlib import Path


def write(out, meta, results):
    count = {s: sum(1 for r in results if r["status"] == s) for s in ("pass", "fail", "error")}
    crashes = sum(len(r["notes"].get("crashes", [])) for r in results)
    meta = {**meta, "counts": count, "crashes": crashes}
    (out / "results.json").write_text(json.dumps({**meta, "tests": results}, ensure_ascii=False, indent=1))

    md = [f"# {meta['branch']} {meta['sha'][:8]}: {count['pass']} pass, {count['fail']} fail, {count['error']} error, {crashes} crashes", "",
          f"Android {meta['device'].get('android')}, {meta['device'].get('locale')}, {meta['seconds']} s", "",
          "| | Test | Suite | s | Problems |", "|---|---|---|---|---|"]
    for r in results:
        problems = "<br>".join(x.replace("|", "\\|").replace("\n", " ")[:400] for x in r["failures"])
        md.append(f"| {r['status']} | {r['name']}{' (v6)' if r['feature'] else ''} | {r['suite']} | {r['seconds']} | {problems} |")
    for r in results:
        probes = r["notes"].get("probes", [])
        if probes:
            md += ["", f"## {r['name']}: {r['notes'].get('score')}", "", "| Context | Proposals | Expected ones found |", "|---|---|---|"]
            md += [f"| {x['context']} | {' · '.join(x['suggestions'])} | {', '.join(x['hits']) or '-'} |" for x in probes]
    for r in results:
        if r["shots"]:
            md += ["", f"## {r['name']} ({r['suite']})", "", r["doc"], "", " ".join(f'<img src="shots/{s}" width="200">' for s in r["shots"])]
    (out / "summary.md").write_text("\n".join(md) + "\n")


def join(parts, out):
    out.mkdir(parents=True, exist_ok=True)
    results, meta = [], None
    for part in sorted(p for p in parts.iterdir() if p.is_dir()):
        suite = part.name
        for f in part.rglob("*"):
            if f.is_file() and f.name not in ("results.json", "summary.md"):
                # shots/x.png -> shots/<suite>-x.png
                target = out / f.relative_to(part).with_name(f"{suite}-{f.name}")
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy(f, target)
        try:
            data = json.loads((part / "results.json").read_text())
        except (OSError, ValueError):
            results.append({"name": "harness", "suite": suite, "feature": None, "status": "error", "doc": "",
                            "failures": ["this suite left no results: see its run.txt"], "traceback": None, "notes": {}, "shots": [], "seconds": 0})
            continue
        for r in data["tests"]:
            r["shots"] = [f"{suite}-{s}" for s in r["shots"]]
            results.append(r)
        if meta:
            meta["seconds"] = max(meta["seconds"], data["seconds"])
        else:
            meta = {x: data[x] for x in ("sha", "branch", "device", "seconds")}
    write(out, meta or {"sha": "?", "branch": "?", "device": {}, "seconds": 0}, results)


if __name__ == "__main__":
    join(Path(sys.argv[1]), Path(sys.argv[2]))
