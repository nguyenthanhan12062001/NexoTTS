#!/usr/bin/env python3
"""Validates GitHub Actions workflows, composite actions, and workflow-manifest.json."""

from __future__ import annotations

import json
import os
import re
import subprocess
import sys
from pathlib import Path

try:
    import yaml  # type: ignore
except ImportError:
    yaml = None


def parse_yaml_file(path: Path) -> dict:
    text = path.read_text(encoding="utf-8")
    if "\t" in text:
        raise ValueError(f"Tab indentation detected in YAML file: {path}")
    if yaml is not None:
        data = yaml.safe_load(text)
        if not isinstance(data, dict):
            raise ValueError(f"Root YAML element must be a mapping in {path}")
        return data
    # Minimal deterministic check when PyYAML is unavailable in offline test environments
    lines = text.splitlines()
    has_jobs_or_runs = any(re.match(r"^(jobs|runs|on|name)\s*:", ln) for ln in lines)
    if not has_jobs_or_runs:
        raise ValueError(f"Missing expected top-level YAML keys in {path}")
    jobs: dict[str, dict] = {}
    current_job: str | None = None
    in_jobs = False
    for ln in lines:
        if re.match(r"^jobs\s*:\s*$", ln):
            in_jobs = True
            current_job = None
            continue
        if in_jobs and re.match(r"^\S", ln):
            in_jobs = False
            current_job = None
        if in_jobs:
            m_job = re.match(r"^  ([A-Za-z0-9_-]+)\s*:\s*$", ln)
            if m_job:
                current_job = m_job.group(1)
                jobs[current_job] = {}
            elif current_job:
                m_needs_inline = re.match(r"^    needs\s*:\s*\[([^\]]+)\]", ln)
                m_needs_single = re.match(r"^    needs\s*:\s*([A-Za-z0-9_-]+)\s*$", ln)
                if m_needs_inline:
                    jobs[current_job]["needs"] = [x.strip() for x in m_needs_inline.group(1).split(",") if x.strip()]
                elif m_needs_single:
                    jobs[current_job]["needs"] = m_needs_single.group(1)
    return {"name": path.stem, "jobs": jobs}


def validate_dag(workflow_path: Path, data: dict) -> list[str]:
    errors: list[str] = []
    jobs = data.get("jobs") or {}
    if not isinstance(jobs, dict) or not jobs:
        if workflow_path.name != "action.yml":
            errors.append(f"{workflow_path}: workflow must define at least one job.")
        return errors

    for job_id, job_cfg in jobs.items():
        if not isinstance(job_cfg, dict):
            continue
        needs = job_cfg.get("needs")
        deps = [needs] if isinstance(needs, str) else list(needs or [])
        for dep in deps:
            if dep not in jobs:
                errors.append(f"{workflow_path}: job '{job_id}' depends on missing job '{dep}'.")
            if dep == job_id:
                errors.append(f"{workflow_path}: job '{job_id}' cannot depend on itself.")

    # Detect cycles via DFS
    visiting: set[str] = set()
    visited: set[str] = set()

    def dfs(node: str) -> None:
        if node in visiting:
            errors.append(f"{workflow_path}: cyclic job dependency involving '{node}'.")
            return
        if node in visited:
            return
        visiting.add(node)
        cfg = jobs.get(node) or {}
        needs = cfg.get("needs") if isinstance(cfg, dict) else None
        deps = [needs] if isinstance(needs, str) else list(needs or [])
        for dep in deps:
            if dep in jobs:
                dfs(dep)
        visiting.remove(node)
        visited.add(node)

    for j in jobs:
        dfs(j)
    return errors


def inspect_security_and_breaking_diffs(repo_root: Path, base_ref: str | None) -> tuple[list[str], bool]:
    warnings: list[str] = []
    breaking_detected = False
    if not base_ref or not (repo_root / ".git").exists():
        return warnings, breaking_detected
    try:
        diff = subprocess.check_output(
            ["git", "diff", f"{base_ref}..HEAD", "--", ".github/"],
            cwd=repo_root,
            text=True,
            stderr=subprocess.DEVNULL,
        )
    except subprocess.CalledProcessError:
        return warnings, breaking_detected

    if re.search(r"^[+-]\s*permissions\s*:", diff, re.MULTILINE):
        warnings.append("Detected workflow permissions change in .github/ diff.")
    if re.search(r"secrets\.[A-Z0-9_]+", diff):
        warnings.append("Detected secrets reference change in .github/ diff.")
    if re.search(r"^-\s*(workflow_call|inputs|outputs|RELEASE_KEYSTORE_BASE64|KEYSTORE_PATH)\b", diff, re.MULTILINE):
        breaking_detected = True
        warnings.append("Potential breaking workflow interface or signing contract removal detected.")
    return warnings, breaking_detected


def validate_repo(repo_root: Path, base_ref: str | None = None) -> int:
    errors: list[str] = []
    manifest_path = repo_root / ".github" / "workflow-manifest.json"
    if not manifest_path.exists():
        print("ERROR: Missing .github/workflow-manifest.json", file=sys.stderr)
        return 1

    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    wf_version = manifest.get("wfVersion", "")
    if not re.match(r"^\d+\.\d+\.\d+$", wf_version):
        errors.append(f"Invalid wfVersion '{wf_version}' in workflow-manifest.json.")

    workflows_dir = repo_root / ".github" / "workflows"
    actions_dir = repo_root / ".github" / "actions"
    seen_workflow_names: dict[str, str] = {}
    seen_concurrency_groups: dict[str, str] = {}

    yaml_files = sorted(workflows_dir.glob("*.yml")) + sorted(actions_dir.glob("*/action.yml"))
    if not yaml_files:
        errors.append("No workflow or composite action YAML files found.")

    for yf in yaml_files:
        try:
            parsed = parse_yaml_file(yf)
        except Exception as exc:
            errors.append(f"YAML parse error in {yf}: {exc}")
            continue

        if yf.parent == workflows_dir:
            wf_name = str(parsed.get("name", yf.name))
            if wf_name in seen_workflow_names:
                errors.append(f"Duplicate workflow name '{wf_name}' in {yf.name} and {seen_workflow_names[wf_name]}.")
            seen_workflow_names[wf_name] = yf.name

            conc = parsed.get("concurrency")
            if isinstance(conc, dict) and isinstance(conc.get("group"), str):
                grp = conc["group"]
                if grp in seen_concurrency_groups and "${{" not in grp:
                    errors.append(f"Static concurrency group '{grp}' collides between {yf.name} and {seen_concurrency_groups[grp]}.")
                seen_concurrency_groups[grp] = yf.name

            errors.extend(validate_dag(yf, parsed))

    # Ensure manifest lists every workflow file
    declared = set((manifest.get("workflows") or {}).keys())
    actual = {p.name for p in workflows_dir.glob("*.yml")}
    missing_from_manifest = actual - declared
    if missing_from_manifest:
        errors.append(f"Workflows missing from workflow-manifest.json: {sorted(missing_from_manifest)}")

    warnings, breaking_detected = inspect_security_and_breaking_diffs(repo_root, base_ref)
    for w in warnings:
        print(f"NOTICE: {w}")

    if breaking_detected:
        milestones = manifest.get("milestones") or []
        latest_milestone = milestones[-1] if milestones else {}
        if latest_milestone.get("wfVersion") != wf_version or latest_milestone.get("changeType") != "major":
            errors.append(
                "Breaking workflow change detected without matching major wfVersion milestone in workflow-manifest.json."
            )

    if errors:
        for err in errors:
            print(f"ERROR: {err}", file=sys.stderr)
        return 1

    print(f"Workflow governance OK (wfVersion={wf_version}, files={len(yaml_files)}).")
    return 0


def main() -> int:
    root = Path(sys.argv[1]) if len(sys.argv) > 1 else Path.cwd()
    base_ref = os.environ.get("WORKFLOW_DIFF_BASE") or (sys.argv[2] if len(sys.argv) > 2 else None)
    return validate_repo(root, base_ref)


if __name__ == "__main__":
    sys.exit(main())
