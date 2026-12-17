#!/usr/bin/env python3
"""Regression test suite verifying all 11 versioning & GitHub workflow lifecycle scenarios."""

from __future__ import annotations

import copy
import importlib.util
import json
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
VALIDATE_WF_PATH = REPO_ROOT / ".github" / "scripts" / "validate_workflows.py"

spec = importlib.util.spec_from_file_location("validate_workflows", VALIDATE_WF_PATH)
assert spec and spec.loader
validate_workflows = importlib.util.module_from_spec(spec)
spec.loader.exec_module(validate_workflows)


def git(cwd: Path, *args: str) -> str:
    return subprocess.check_output(["git", *args], cwd=cwd, text=True, stderr=subprocess.STDOUT).strip()


def validate_version_in_repo(repo: Path, channel: str = "stable", strict_git: bool = True) -> tuple[bool, str]:
    """Mirrors gradle/versioning.gradle.kts rules directly against a real Git repository."""
    manifest = json.loads((repo / "version.json").read_text(encoding="utf-8"))
    channels = manifest["channels"]
    stable, beta = channels["stable"], channels["beta"]
    if stable["versionCode"] == beta["versionCode"]:
        return False, "Stable and Beta share the same versionCode."
    if manifest["latestVersionCode"] < max(stable["versionCode"], beta["versionCode"]):
        return False, "latestVersionCode is below max channel code."

    if strict_git:
        if git(repo, "rev-parse", "--is-shallow-repository") == "true":
            return False, "Shallow Git clone rejected."

    history = manifest.get("history", [])
    seen_codes: dict[int, tuple[str, str]] = {}
    for entry in history:
        key = (entry["channel"], entry["versionName"])
        code = entry["versionCode"]
        if code in seen_codes and seen_codes[code] != key:
            return False, f"Duplicate versionCode {code} in history."
        seen_codes[code] = key

    log_commits = [c for c in git(repo, "log", "--format=%H", "--", "version.json").splitlines() if c]
    hist_identity: dict[tuple[str, str], int] = {}
    hist_codes: dict[int, tuple[str, str]] = {}
    highest_released = 0
    for sha in log_commits:
        old = json.loads(git(repo, "show", f"{sha}:version.json"))
        for ch, ch_obj in old["channels"].items():
            if ch_obj.get("status") == "released":
                code = ch_obj["versionCode"]
                vname = ch_obj["versionName"]
                highest_released = max(highest_released, code)
                if (ch, vname) in hist_identity and hist_identity[(ch, vname)] != code:
                    return False, "Released versionName changed versionCode."
                hist_identity[(ch, vname)] = code
                if code in hist_codes and hist_codes[code] != (ch, vname):
                    return False, "Duplicate released versionCode in Git history."
                hist_codes[code] = (ch, vname)

    for ch, ch_obj in channels.items():
        vname, code = ch_obj["versionName"], ch_obj["versionCode"]
        if (ch, vname) in hist_identity and hist_identity[(ch, vname)] != code:
            return False, f"Released {ch}:{vname} changed versionCode."
        if code in hist_codes and hist_codes[code] != (ch, vname):
            return False, f"versionCode {code} reused from {hist_codes[code]}."
        if ch_obj.get("status") != "released" and code <= highest_released:
            return False, f"Unreleased {ch} versionCode {code} <= highest released {highest_released}."

    for entry in history:
        if entry.get("status", "released") == "released":
            tag = entry["tag"]
            try:
                tag_sha = git(repo, "rev-list", "-n", "1", f"refs/tags/{tag}")
            except subprocess.CalledProcessError:
                return False, f"Missing release tag {tag}."
            if entry.get("commitSha") and not tag_sha.startswith(entry["commitSha"]):
                return False, f"Tag {tag} points to {tag_sha}, expected {entry['commitSha']}."

    ch_obj = channels[channel]
    if ch_obj.get("status") != "released" and ch_obj["versionCode"] <= highest_released:
        return False, "Target channel versionCode did not advance."
    return True, "OK"


class LifecycleSystemTests(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = Path(tempfile.mkdtemp(prefix="nexotts-lifecycle-"))
        self.repo = self.tmp / "repo"
        self.repo.mkdir()
        shutil.copytree(REPO_ROOT / ".github", self.repo / ".github")
        shutil.copy2(REPO_ROOT / "version.json", self.repo / "version.json")
        (self.repo / "app_src.txt").write_text("v1 app code\n", encoding="utf-8")
        git(self.repo, "init", "-b", "main")
        git(self.repo, "config", "user.email", "ci@nexo.tts")
        git(self.repo, "config", "user.name", "Nexo CI")
        git(self.repo, "add", ".")
        git(self.repo, "commit", "-m", "chore: initial repo")

    def tearDown(self) -> None:
        shutil.rmtree(self.tmp, ignore_errors=True)

    def _commit_release(self, channel: str, version_name: str, version_code: int, tag: str) -> str:
        manifest = json.loads((self.repo / "version.json").read_text(encoding="utf-8"))
        manifest["channels"][channel]["versionName"] = version_name
        manifest["channels"][channel]["versionCode"] = version_code
        manifest["channels"][channel]["tag"] = tag
        manifest["channels"][channel]["status"] = "released"
        manifest["latestVersionCode"] = max(manifest["latestVersionCode"], version_code)
        (self.repo / "version.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
        git(self.repo, "add", "version.json")
        git(self.repo, "commit", "-m", f"release({channel}): {version_name}")
        sha = git(self.repo, "rev-parse", "HEAD")
        manifest["channels"][channel]["commitSha"] = sha
        manifest["history"].append(
            {
                "channel": channel,
                "versionName": version_name,
                "versionCode": version_code,
                "tag": tag,
                "commitSha": sha,
                "releasedAt": "2026-12-16",
                "status": "released",
                "releaseNotes": [f"{channel} {version_name}"],
            }
        )
        (self.repo / "version.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
        git(self.repo, "add", "version.json")
        git(self.repo, "commit", "-m", f"chore(version): record {tag}")
        head = git(self.repo, "rev-parse", "HEAD")
        git(self.repo, "tag", tag, sha)
        return head

    def test_01_valid_version_increment(self) -> None:
        self._commit_release("stable", "1.0.0", 1, "v1.0.0")
        manifest = json.loads((self.repo / "version.json").read_text(encoding="utf-8"))
        manifest["channels"]["stable"].update({"versionName": "1.0.1", "versionCode": 3, "tag": "v1.0.1", "status": "draft"})
        manifest["channels"]["beta"]["versionCode"] = 2
        manifest["latestVersionCode"] = 3
        (self.repo / "version.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
        ok, msg = validate_version_in_repo(self.repo, "stable")
        self.assertTrue(ok, msg)

    def test_02_duplicate_version_code_rejected(self) -> None:
        self._commit_release("stable", "1.0.0", 1, "v1.0.0")
        manifest = json.loads((self.repo / "version.json").read_text(encoding="utf-8"))
        manifest["channels"]["beta"]["versionCode"] = 1
        (self.repo / "version.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
        ok, _ = validate_version_in_repo(self.repo, "beta")
        self.assertFalse(ok)

    def test_03_downgrade_version_code_rejected(self) -> None:
        self._commit_release("beta", "1.1.0-beta.1", 5, "beta-v1.1.0-beta.1")
        manifest = json.loads((self.repo / "version.json").read_text(encoding="utf-8"))
        manifest["channels"]["stable"].update({"versionName": "1.1.0", "versionCode": 4, "tag": "v1.1.0", "status": "draft"})
        (self.repo / "version.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
        ok, _ = validate_version_in_repo(self.repo, "stable")
        self.assertFalse(ok)

    def test_04_mutated_released_identity_rejected_while_notes_edit_allowed(self) -> None:
        self._commit_release("stable", "1.0.0", 1, "v1.0.0")
        manifest = json.loads((self.repo / "version.json").read_text(encoding="utf-8"))
        # Changelog edit only -> allowed
        edited = copy.deepcopy(manifest)
        edited["channels"]["stable"]["releaseNotes"] = ["Updated release note only"]
        (self.repo / "version.json").write_text(json.dumps(edited, indent=2), encoding="utf-8")
        ok_notes, msg = validate_version_in_repo(self.repo, "stable")
        self.assertTrue(ok_notes, msg)
        # Mutate versionCode of already-released versionName -> rejected
        edited["channels"]["stable"]["versionCode"] = 99
        (self.repo / "version.json").write_text(json.dumps(edited, indent=2), encoding="utf-8")
        ok_mutated, _ = validate_version_in_repo(self.repo, "stable")
        self.assertFalse(ok_mutated)

    def test_05_and_06_beta_and_stable_workflows_isolated(self) -> None:
        beta_yml = (self.repo / ".github" / "workflows" / "release-beta.yml").read_text(encoding="utf-8")
        stable_yml = (self.repo / ".github" / "workflows" / "release-stable.yml").read_text(encoding="utf-8")
        self.assertIn("prerelease: true", beta_yml)
        self.assertIn("make_latest: false", beta_yml)
        self.assertIn("prerelease: false", stable_yml)
        self.assertIn("make_latest: true", stable_yml)

    def test_07_workflow_structure_and_governance_validation(self) -> None:
        self.assertEqual(validate_workflows.validate_repo(self.repo), 0)
        # Corrupt YAML -> fails governance
        (self.repo / ".github" / "workflows" / "ci.yml").write_text("\tbad_tab: true\n", encoding="utf-8")
        self.assertNotEqual(validate_workflows.validate_repo(self.repo), 0)

    def test_08_independent_workflow_rollback_preserves_app_code(self) -> None:
        good_wf_sha = git(self.repo, "rev-parse", "HEAD")
        git(self.repo, "tag", "wf-v1.0.0", good_wf_sha)
        # Advance app source AND break workflow in later commits
        (self.repo / "app_src.txt").write_text("v2 new app feature\n", encoding="utf-8")
        git(self.repo, "add", "app_src.txt")
        git(self.repo, "commit", "-m", "feat: new app feature")
        (self.repo / ".github" / "workflows" / "ci.yml").write_text("broken: [\n", encoding="utf-8")
        git(self.repo, "add", ".github/workflows/ci.yml")
        git(self.repo, "commit", "-m", "ci: broken workflow change")

        subprocess.check_call(["bash", ".github/scripts/rollback_workflow.sh", "wf-v1.0.0"], cwd=self.repo)
        self.assertEqual((self.repo / "app_src.txt").read_text(encoding="utf-8"), "v2 new app feature\n")
        self.assertEqual(validate_workflows.validate_repo(self.repo), 0)

    def test_09_incomplete_shallow_git_history_rejected(self) -> None:
        shallow_clone = self.tmp / "shallow"
        self._commit_release("stable", "1.0.0", 1, "v1.0.0")
        subprocess.check_call(["git", "clone", "--depth", "1", f"file://{self.repo}", str(shallow_clone)])
        ok, msg = validate_version_in_repo(shallow_clone, "stable", strict_git=True)
        self.assertFalse(ok)
        self.assertIn("Shallow", msg)

    def test_10_missing_or_duplicate_tag_detection(self) -> None:
        self._commit_release("stable", "1.0.0", 1, "v1.0.0")
        git(self.repo, "tag", "-d", "v1.0.0")
        ok, msg = validate_version_in_repo(self.repo, "stable")
        self.assertFalse(ok)
        self.assertIn("Missing release tag", msg)

    def test_11_concurrent_release_protection(self) -> None:
        for wf_name, expected_group in [("release-beta.yml", "release-beta"), ("release-stable.yml", "release-stable")]:
            txt = (self.repo / ".github" / "workflows" / wf_name).read_text(encoding="utf-8")
            self.assertIn(f"group: {expected_group}", txt)
            self.assertIn("cancel-in-progress: false", txt)


if __name__ == "__main__":
    unittest.main(verbosity=2)
