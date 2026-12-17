#!/usr/bin/env python3
"""Generates build & release provenance metadata linking artifact, source commit, app version, and workflow version."""

from __future__ import annotations

import hashlib
import json
import os
import re
import sys
from datetime import datetime, timezone
from pathlib import Path


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def collect_external_actions(repo_root: Path) -> list[dict[str, str]]:
    actions: list[dict[str, str]] = []
    seen: set[tuple[str, str]] = set()
    for p in list((repo_root / ".github" / "workflows").glob("*.yml")) + list(
        (repo_root / ".github" / "actions").glob("*/action.yml")
    ):
        text = p.read_text(encoding="utf-8")
        for match in re.finditer(r"uses:\s*([A-Za-z0-9_.-]+/[A-Za-z0-9_./-]+)@([A-Za-z0-9_.-]+)", text):
            name, ref = match.group(1), match.group(2)
            if (name, ref) not in seen:
                seen.add((name, ref))
                actions.append({"action": name, "ref": ref, "declaredIn": str(p.relative_to(repo_root))})
    return sorted(actions, key=lambda x: x["action"])


def main() -> int:
    repo_root = Path(os.environ.get("GITHUB_WORKSPACE", ".")).resolve()
    out_file = Path(sys.argv[1]) if len(sys.argv) > 1 else repo_root / "build" / "release" / "provenance.json"
    channel = sys.argv[2] if len(sys.argv) > 2 else os.environ.get("NEXO_CHANNEL", "stable")
    artifact_paths = [Path(p) for p in sys.argv[3:]]

    version_json = json.loads((repo_root / "version.json").read_text(encoding="utf-8"))
    wf_manifest = json.loads((repo_root / ".github" / "workflow-manifest.json").read_text(encoding="utf-8"))
    channel_info = version_json["channels"][channel]

    artifacts = []
    for ap in artifact_paths:
        if ap.is_file():
            artifacts.append(
                {
                    "file": ap.name,
                    "bytes": ap.stat().st_size,
                    "sha256": sha256_file(ap),
                }
            )

    provenance = {
        "schemaVersion": 1,
        "generatedAtUtc": datetime.now(timezone.utc).isoformat(),
        "application": {
            "appName": version_json["appName"],
            "applicationId": version_json["applicationId"],
            "channel": channel,
            "versionName": channel_info["versionName"],
            "versionCode": channel_info["versionCode"],
            "tag": channel_info["tag"],
        },
        "source": {
            "commitSha": os.environ.get("GITHUB_SHA", ""),
            "ref": os.environ.get("GITHUB_REF", ""),
            "refName": os.environ.get("GITHUB_REF_NAME", ""),
            "repository": os.environ.get("GITHUB_REPOSITORY", ""),
        },
        "workflow": {
            "wfVersion": wf_manifest["wfVersion"],
            "wfTag": wf_manifest.get("currentTag", ""),
            "workflowRef": os.environ.get("GITHUB_WORKFLOW_REF", ""),
            "workflowName": os.environ.get("GITHUB_WORKFLOW", ""),
            "runId": os.environ.get("GITHUB_RUN_ID", ""),
            "runNumber": os.environ.get("GITHUB_RUN_NUMBER", ""),
            "externalActions": collect_external_actions(repo_root),
        },
        "artifacts": artifacts,
    }

    out_file.parent.mkdir(parents=True, exist_ok=True)
    out_file.write_text(json.dumps(provenance, indent=2) + "\n", encoding="utf-8")
    print(f"Generated provenance metadata at {out_file}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
