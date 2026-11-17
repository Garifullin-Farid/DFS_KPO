#!/usr/bin/env python3
import argparse
import csv
import glob
import json
import os
import subprocess
import sys
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone


def read_json(path):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return None


def pct(covered, missed):
    total = covered + missed
    return round(100.0 * covered / total, 1) if total else None


def checkstyle(backend_dir):
    path = os.path.join(backend_dir, "checkstyle-result.xml")
    if not os.path.exists(path):
        return None
    errors = warnings = 0
    for item in ET.parse(path).getroot().iter("error"):
        severity = item.get("severity", "error")
        if severity == "error":
            errors += 1
        elif severity == "warning":
            warnings += 1
    return {"errors": errors, "warnings": warnings}


def eslint(frontend_dir):
    data = read_json(os.path.join(frontend_dir, "eslint-report.json"))
    if data is None:
        return None
    return {
        "errors": sum(item.get("errorCount", 0) for item in data),
        "warnings": sum(item.get("warningCount", 0) for item in data),
    }


def jacoco(backend_dir):
    path = os.path.join(backend_dir, "jacoco", "jacoco.xml")
    if not os.path.exists(path):
        return None
    result = {}
    for counter in ET.parse(path).getroot().findall("counter"):
        kind = counter.get("type")
        if kind in ("LINE", "BRANCH"):
            value = pct(int(counter.get("covered")), int(counter.get("missed")))
            result["line_pct" if kind == "LINE" else "branch_pct"] = value
    return result or None


def vitest_coverage(frontend_dir):
    data = read_json(os.path.join(frontend_dir, "coverage", "coverage-summary.json"))
    if not data or "total" not in data:
        return None
    total = data["total"]
    return {
        "line_pct": total.get("lines", {}).get("pct"),
        "branch_pct": total.get("branches", {}).get("pct"),
    }


def junit_totals(paths):
    tests = failed = skipped = 0
    seconds = 0.0
    found = False
    for path in paths:
        try:
            root = ET.parse(path).getroot()
        except (OSError, ET.ParseError):
            continue
        suites = [root] if root.tag == "testsuite" else list(root.iter("testsuite"))
        for suite in suites:
            found = True
            tests += int(suite.get("tests", 0))
            failed += int(suite.get("failures", 0)) + int(suite.get("errors", 0))
            skipped += int(suite.get("skipped", 0))
            seconds += float(suite.get("time", 0) or 0)
    if not found:
        return None
    return {"total": tests, "passed": tests - failed - skipped, "failed": failed,
            "skipped": skipped, "seconds": round(seconds, 2)}


def backend_tests(backend_dir):
    paths = glob.glob(os.path.join(backend_dir, "surefire-reports", "TEST-*.xml"))
    paths += glob.glob(os.path.join(backend_dir, "failsafe-reports", "TEST-*.xml"))
    return junit_totals(paths)


def frontend_tests(frontend_dir):
    return junit_totals(glob.glob(os.path.join(frontend_dir, "test-results", "*.xml")))


def lizard(path):
    if not path or not os.path.exists(path):
        return None
    values = []
    with open(path, encoding="utf-8", newline="") as f:
        for row in csv.reader(f):
            if len(row) > 1 and row[1].isdigit():
                values.append(int(row[1]))
    if not values:
        return None
    return {
        "functions": len(values),
        "average_ccn": round(sum(values) / len(values), 2),
        "max_ccn": max(values),
        "over_10": sum(1 for v in values if v > 10),
    }


def run(cmd):
    try:
        out = subprocess.run(cmd, capture_output=True, text=True, check=True, encoding="utf-8")
        return out.stdout
    except (OSError, subprocess.CalledProcessError):
        return None


def git_metrics(days):
    count = run(["git", "rev-list", "--count", "HEAD"])
    if count is None:
        return None
    since = (datetime.now(timezone.utc) - timedelta(days=days)).strftime("%Y-%m-%d")
    recent = run(["git", "rev-list", "--count", "--since=" + since, "HEAD"])
    numstat = run(["git", "log", "--no-merges", "--numstat", "--format=@@%H"]) or ""
    sizes, current = [], None
    for line in numstat.splitlines():
        if line.startswith("@@"):
            if current is not None:
                sizes.append(current)
            current = 0
        elif line.strip() and current is not None:
            parts = line.split("\t")
            if len(parts) >= 2:
                current += int(parts[0]) if parts[0].isdigit() else 0
                current += int(parts[1]) if parts[1].isdigit() else 0
    if current is not None:
        sizes.append(current)
    return {
        "total_commits": int(count.strip()),
        "commits_last_period": int(recent.strip()) if recent else None,
        "period_days": days,
        "avg_commit_size_lines": round(sum(sizes) / len(sizes), 1) if sizes else None,
    }


def gh_json(endpoint):
    out = run(["gh", "api", endpoint])
    if out is None:
        return None
    try:
        return json.loads(out)
    except ValueError:
        return None


def parse_time(value):
    return datetime.fromisoformat(value.replace("Z", "+00:00")) if value else None


def github_metrics():
    repo = os.environ.get("GITHUB_REPOSITORY")
    if not repo or not os.environ.get("GH_TOKEN"):
        return None
    result = {}
    runs = gh_json(f"repos/{repo}/actions/runs?per_page=100&status=completed")
    if runs and runs.get("workflow_runs"):
        items = runs["workflow_runs"]
        ok = sum(1 for r in items if r.get("conclusion") == "success")
        durations = []
        for r in items:
            start, end = parse_time(r.get("run_started_at")), parse_time(r.get("updated_at"))
            if start and end:
                durations.append((end - start).total_seconds())
        result["pipeline"] = {
            "runs": len(items),
            "success_rate_pct": round(100.0 * ok / len(items), 1),
            "avg_duration_seconds": round(sum(durations) / len(durations), 1) if durations else None,
        }
    pulls = gh_json(f"repos/{repo}/pulls?state=all&per_page=100")
    if pulls is not None:
        merged = [p for p in pulls if p.get("merged_at")]
        lifetimes = [(parse_time(p["merged_at"]) - parse_time(p["created_at"])).total_seconds() / 3600
                     for p in merged]
        result["pull_requests"] = {
            "open": sum(1 for p in pulls if p.get("state") == "open"),
            "closed": sum(1 for p in pulls if p.get("state") == "closed"),
            "merged": len(merged),
            "avg_branch_lifetime_hours": round(sum(lifetimes) / len(lifetimes), 1) if lifetimes else None,
        }
    releases = gh_json(f"repos/{repo}/releases?per_page=100")
    if releases is not None:
        result["releases"] = {"count": len(releases)}
    return result or None


def fmt(value, suffix=""):
    return "н/д" if value is None else f"{value}{suffix}"


def markdown(label, m):
    lines = [f"# Метрики качества: {label}", "", f"Дата замера: {m['date']}", "",
             "| Метрика | Значение | Источник |", "|---|---|---|"]

    def row(name, value, source):
        lines.append(f"| {name} | {value} | {source} |")

    cs, es = m.get("checkstyle"), m.get("eslint")
    row("Ошибки / предупреждения линтера (Java)",
        f"{cs['errors']} / {cs['warnings']}" if cs else "н/д", "Checkstyle")
    row("Ошибки / предупреждения линтера (JavaScript)",
        f"{es['errors']} / {es['warnings']}" if es else "н/д", "ESLint")
    jc, vc = m.get("coverage_backend"), m.get("coverage_frontend")
    row("Покрытие строк, серверная часть", fmt(jc and jc.get("line_pct"), " %"), "JaCoCo")
    row("Покрытие ветвлений, серверная часть", fmt(jc and jc.get("branch_pct"), " %"), "JaCoCo")
    row("Покрытие строк, интерфейс", fmt(vc and vc.get("line_pct"), " %"), "Vitest (v8)")
    row("Покрытие ветвлений, интерфейс", fmt(vc and vc.get("branch_pct"), " %"), "Vitest (v8)")
    for key, title in (("tests_backend", "серверная часть"), ("tests_frontend", "интерфейс")):
        t = m.get(key)
        row(f"Тесты ({title}): пройдено / упало / всего",
            f"{t['passed']} / {t['failed']} / {t['total']}" if t else "н/д", "JUnit-отчёты")
        row(f"Время выполнения тестов ({title})", fmt(t and t["seconds"], " с"), "JUnit-отчёты")
    cx = m.get("complexity")
    row("Цикломатическая сложность: средняя / максимальная",
        f"{cx['average_ccn']} / {cx['max_ccn']}" if cx else "н/д", "Lizard")
    row("Функций со сложностью больше 10", fmt(cx and cx["over_10"]), "Lizard")
    g = m.get("git")
    row("Коммитов всего / за последние 14 дней",
        f"{g['total_commits']} / {fmt(g['commits_last_period'])}" if g else "н/д", "git log")
    row("Средний размер коммита, строк", fmt(g and g["avg_commit_size_lines"]), "git log")
    gh = m.get("github") or {}
    pl, pr, rl = gh.get("pipeline"), gh.get("pull_requests"), gh.get("releases")
    row("Доля успешных запусков пайплайна", fmt(pl and pl["success_rate_pct"], " %"), "GitHub API")
    row("Среднее время пайплайна", fmt(pl and pl["avg_duration_seconds"], " с"), "GitHub API")
    row("Pull request: открыто / закрыто (влито)",
        f"{pr['open']} / {pr['closed']} ({pr['merged']})" if pr else "н/д", "GitHub API")
    row("Среднее время жизни ветки, ч", fmt(pr and pr["avg_branch_lifetime_hours"]), "GitHub API")
    row("Выпущено релизов", fmt(rl and rl["count"]), "GitHub API")
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description="Сбор метрик качества проекта")
    parser.add_argument("--label", default="manual", help="метка замера (например, v0.1.0)")
    parser.add_argument("--backend", default="reports/backend", help="папка с отчётами серверной части")
    parser.add_argument("--frontend", default="reports/frontend", help="папка с отчётами интерфейса")
    parser.add_argument("--lizard", default="lizard.csv", help="CSV-файл Lizard")
    parser.add_argument("--days", type=int, default=14, help="период для частоты коммитов, дней")
    parser.add_argument("--out", default="metrics", help="папка результата")
    args = parser.parse_args()

    metrics = {
        "label": args.label,
        "date": datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC"),
        "checkstyle": checkstyle(args.backend),
        "eslint": eslint(args.frontend),
        "coverage_backend": jacoco(args.backend),
        "coverage_frontend": vitest_coverage(args.frontend),
        "tests_backend": backend_tests(args.backend),
        "tests_frontend": frontend_tests(args.frontend),
        "complexity": lizard(args.lizard),
        "git": git_metrics(args.days),
        "github": github_metrics(),
    }

    os.makedirs(args.out, exist_ok=True)
    safe = args.label.replace("/", "_")
    json_path = os.path.join(args.out, f"metrics-{safe}.json")
    md_path = os.path.join(args.out, f"metrics-{safe}.md")
    with open(json_path, "w", encoding="utf-8") as f:
        json.dump(metrics, f, ensure_ascii=False, indent=2)
    text = markdown(args.label, metrics)
    with open(md_path, "w", encoding="utf-8") as f:
        f.write(text)

    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as f:
            f.write(text)
    print(json_path, md_path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
