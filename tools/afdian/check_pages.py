"""Read-only GitHub Pages preflight. Optional --require manual or --require scheduled."""
import argparse
import json
import os
import subprocess
import sys

REPO = "repos/dishanhai/gtl_shanhai-dishanhai"
SITE = "https://dishanhai.github.io/gtl_shanhai-dishanhai/"
SECRETS = {"AFDIAN_USER_ID", "AFDIAN_TOKEN", "AFDIAN_CONSENTS", "AFDIAN_PLAN_IDS",
           "AFDIAN_EXCLUDE_IDS", "AFDIAN_EXCLUDE_ORDERS"}


def get(path=""):
    try:
        result = subprocess.run(
            ["gh", "api", "--hostname", "github.com", "--method", "GET", REPO + path],
            stdin=subprocess.DEVNULL, capture_output=True, check=True, timeout=30)
        data = json.loads(result.stdout)
        return data if isinstance(data, dict) else {}
    except (OSError, subprocess.SubprocessError, ValueError, RecursionError):
        # gh diagnostics and JSON payloads can contain confidential information.
        return {}


def named(path, key):
    rows = {}
    for page in range(1, 101):
        data = get(f"{path}?per_page=100&page={page}")
        count, items = data.get("total_count"), data.get(key)
        if type(count) is not int or not isinstance(items, list):
            return None
        for item in items:
            if not isinstance(item, dict) or not isinstance(item.get("name"), str):
                return None
            rows[item["name"]] = item
        if len(rows) == count:
            return rows
        if not items or len(rows) > count:
            return None
    return None


def master_only(path, env):
    policy = env.get("deployment_branch_policy")
    if (not isinstance(policy, dict) or policy.get("protected_branches") is not False
            or policy.get("custom_branch_policies") is not True):
        return False
    data = get(path + "/deployment-branch-policies")
    rules = data.get("branch_policies")
    # A policy named master could also match a tag. Never infer a missing type.
    return (data.get("total_count") == 1 and isinstance(rules, list) and len(rules) == 1
            and isinstance(rules[0], dict) and rules[0].get("name") == "master"
            and rules[0].get("type") == "branch")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    options = parser.add_mutually_exclusive_group()
    options.add_argument("--require", choices=("manual", "scheduled"))
    options.add_argument("--workflow", action="store_true", help="Only verify Pages and the current master SHA")
    options.add_argument("--master-only", action="store_true", help="Verify the current master SHA without Pages")
    args = parser.parse_args(argv)
    mode = args.require
    failures = []

    def check(label, ok):
        if not ok:
            failures.append(label)
        print("[OK]" if ok else "[FAIL]", label)

    if not args.master_only:
        site = get("/pages")
        check("Pages public", site.get("public") is True)
        check("Pages workflow build", site.get("build_type") == "workflow")
        check("Pages URL " + SITE, site.get("html_url") == SITE)
        check("Pages HTTPS enforced", site.get("https_enforced") is True)
    if args.workflow or args.master_only:
        commit = get("/branches/master").get("commit")
        expected = os.environ.get("GITHUB_SHA", "")
        check("Workflow SHA matches master",
              bool(expected.strip()) and isinstance(commit, dict) and commit.get("sha") == expected)
        return int(bool(failures))

    check("Default branch master", get().get("default_branch") == "master")
    permissions = get("/actions/permissions")
    check("Actions enabled", permissions.get("enabled") is True)
    allowed = permissions.get("allowed_actions")
    check("GitHub-owned actions allowed", allowed == "all" or (
        allowed == "selected" and get("/actions/permissions/selected-actions").get("github_owned_allowed") is True))
    workflow = get("/actions/workflows/afdian.yml")
    check("Active .github/workflows/afdian.yml",
          workflow.get("state") == "active" and workflow.get("path") == ".github/workflows/afdian.yml")

    for name in ("afdian-sync", "github-pages"):
        path = "/environments/" + name
        env = get(path)
        check(name + " environment", env.get("name") == name)
        check(name + " restricted to master branch", master_only(path, env))
    secrets = named("/environments/afdian-sync/secrets", "secrets")
    check("afdian-sync secret names readable", secrets is not None)
    if secrets is not None:
        for name in sorted(SECRETS):
            check("Secret " + name, name in secrets)

    variables = named("/actions/variables", "variables")
    check("Repository switches readable", variables is not None)
    if variables is not None:
        for name, required in (("AFDIAN_PAGES_ENABLED", mode is not None),
                               ("AFDIAN_SCHEDULE_ENABLED", mode == "scheduled")):
            value = variables.get(name, {}).get("value", "false")
            if value not in ("true", "false"):
                check(name + " expects true or false", False)
            elif mode == "manual" and name == "AFDIAN_SCHEDULE_ENABLED":
                check(name + " disabled", value == "false")
            elif required or value == "true":
                check(name + " enabled", value == "true")
            else:
                print("[OFF]", name)
    return int(bool(failures))


if __name__ == "__main__":
    sys.exit(main())
