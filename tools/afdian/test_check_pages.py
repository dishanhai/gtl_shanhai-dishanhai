import io
import json
import subprocess
import unittest
from contextlib import redirect_stdout
from unittest.mock import patch

import check_pages as check


class PreflightTest(unittest.TestCase):
    def setUp(self):
        self.variables = []
        self.secrets = [{"name": name} for name in check.SECRETS]
        self.data = {
            "": {"default_branch": "master"},
            "/actions/permissions": {"enabled": True, "allowed_actions": "all"},
            "/actions/workflows/afdian.yml": {"path": ".github/workflows/afdian.yml", "state": "active"},
            "/pages": {"public": True, "build_type": "workflow", "html_url": check.SITE, "https_enforced": True},
        }
        for name in ("afdian-sync", "github-pages"):
            path = "/environments/" + name
            self.data[path] = {"name": name, "deployment_branch_policy": {
                "custom_branch_policies": True, "protected_branches": False}}
            self.data[path + "/deployment-branch-policies"] = {
                "total_count": 1, "branch_policies": [{"name": "master", "type": "branch"}]}
        self.gh = self.enterContext(patch.object(subprocess, "run", side_effect=self.reply))

    def reply(self, cmd, **kwargs):
        self.assertEqual(cmd[:-1], ["gh", "api", "--hostname", "github.com", "--method", "GET"])
        self.assertTrue(cmd[-1].startswith("repos/dishanhai/gtl_shanhai-dishanhai"))
        self.assertTrue(kwargs["capture_output"] and kwargs["check"])
        path = cmd[-1].removeprefix(check.REPO)
        if path == "/actions/variables?per_page=100&page=1":
            body = {"total_count": len(self.variables), "variables": self.variables}
        elif path.startswith("/environments/afdian-sync/secrets?per_page=100&page="):
            offset = (int(path.split("=")[-1]) - 1) * 100
            body = {"total_count": len(self.secrets), "secrets": self.secrets[offset:offset + 100]}
        else:
            body = self.data[path]
        return subprocess.CompletedProcess(cmd, 0, json.dumps(body).encode())

    def run_check(self, expected, *args):
        log = io.StringIO()
        with redirect_stdout(log):
            self.assertEqual(check.main(args), expected)
        self.assertNotIn("synthetic-private", log.getvalue())
        return log.getvalue()

    def test_switches_are_optional_only_until_requested(self):
        self.assertEqual(self.run_check(0).count("[OFF]"), 2)
        self.run_check(1, "--require", "manual")
        self.variables.append({"name": "AFDIAN_PAGES_ENABLED", "value": "true"})
        self.run_check(0, "--require", "manual")
        self.run_check(1, "--require", "scheduled")
        self.variables.append({"name": "AFDIAN_SCHEDULE_ENABLED", "value": "true"})
        self.run_check(0, "--require", "scheduled")
        self.run_check(1, "--require", "manual")
        self.variables[1]["value"] = "false"
        self.run_check(0, "--require", "manual")
        self.variables[1]["value"] = "true"
        self.variables[0]["value"] = "false"
        self.run_check(1, "--require", "scheduled")
        self.variables[0]["value"] = "synthetic-private"
        self.run_check(1)

    def test_environment_secret_names_across_pages(self):
        self.secrets[:0] = [{"name": "synthetic-private" + str(i)} for i in range(100)]
        self.run_check(0)
        missing = self.secrets.pop()["name"]
        self.assertIn("[FAIL] Secret " + missing, self.run_check(1))

    def test_workflow_checks_only_pages_and_current_master(self):
        for head, expected, https, code in [
            ("abc", "abc", True, 0), ("abc", "old", True, 1), ("", "", True, 1),
            ("abc", "", True, 1), (None, "abc", True, 1), ("abc", "abc", False, 1),
        ]:
            with self.subTest(head=head, expected=expected, https=https):
                self.gh.reset_mock()
                self.data["/branches/master"] = {"commit": {"sha": head}}
                self.data["/pages"]["https_enforced"] = https
                with patch.object(check.os, "environ", {"GITHUB_SHA": expected}):
                    self.run_check(code, "--workflow")
                self.assertEqual([call.args[0][-1] for call in self.gh.call_args_list],
                                 [check.REPO + "/pages", check.REPO + "/branches/master"])

    def test_private_check_verifies_master_without_pages(self):
        del self.data["/pages"]
        self.data["/branches/master"] = {"commit": {"sha": "abc"}}
        for expected, code in [("abc", 0), ("old", 1), ("", 1)]:
            self.gh.reset_mock()
            with patch.object(check.os, "environ", {"GITHUB_SHA": expected}):
                self.run_check(code, "--master-only")
            self.gh.assert_called_once()
            self.assertEqual(self.gh.call_args.args[0][-1], check.REPO + "/branches/master")

    def test_disabled_wrong_or_unrestricted_settings_fail(self):
        for path, field, invalid in [
            ("", "default_branch", "next"),
            ("/actions/permissions", "enabled", False),
            ("/actions/permissions", "allowed_actions", "local_only"),
            ("/actions/workflows/afdian.yml", "state", "disabled_manually"),
            ("/environments/github-pages", "deployment_branch_policy", None),
            ("/environments/afdian-sync/deployment-branch-policies", "branch_policies",
             [{"name": "master", "type": "tag"}]),
            ("/environments/afdian-sync/deployment-branch-policies", "branch_policies",
             [{"name": "master"}]),
            ("/pages", "public", False), ("/pages", "build_type", "legacy"),
            ("/pages", "html_url", "synthetic-private"), ("/pages", "https_enforced", False),
        ]:
            with self.subTest(field=field), patch.dict(self.data[path], {field: invalid}):
                self.run_check(1)

    def test_selected_actions_and_redacted_errors(self):
        self.data["/actions/permissions"]["allowed_actions"] = "selected"
        self.data["/actions/permissions/selected-actions"] = {"github_owned_allowed": True}
        self.run_check(0)
        self.gh.side_effect = subprocess.CalledProcessError(1, "synthetic-private", stderr=b"synthetic-private")
        self.run_check(1)
        self.gh.side_effect = None
        self.gh.return_value = subprocess.CompletedProcess([], 0, b"synthetic-private")
        self.run_check(1)
