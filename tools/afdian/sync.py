"""Server-only Afdian reconciliation. Publish only sponsors-v2.json."""
import argparse
from datetime import datetime, timedelta, timezone
from decimal import Decimal
import json
import os
from pathlib import Path
import re
import sys
from tempfile import NamedTemporaryFile
import time
import unicodedata

import api

CST = timezone(timedelta(hours=8))
TIERS = {"MAX赞助": "max", "超级赞助": "super", "高级赞助": "advanced", "请我来杯奶茶": "tea"}
FLAGS = {"confirmed", "anonymous", "useNickname", "showAmount", "showDates", "showTier", "showEffects"}
# Name display is the only default. Amount, dates, tier and effect are separate
# consent fields and must be explicitly enabled for each sponsor.
DEFAULT_FIELDS = dict(showAmount=False, showDates=False, showTier=False, showEffects=False)


def display(value):
    if not isinstance(value, str):
        raise ValueError("missing display text")
    text = "".join(c for c in value if c != "§" and not unicodedata.category(c).startswith("C"))
    return " ".join(text.split())[:64].strip()


def unique_object(pairs):
    result = dict(pairs)
    if len(result) != len(pairs):
        raise ValueError("duplicate consent key")
    return result


def exclusions(key, strict):
    value = os.environ.get(key, "").strip()
    if value == "none" or (not strict and not value):
        return set()
    ids = {s.strip() for s in value.split(",")}
    if any(not s or s == "none" or any(c.isspace() for c in s) for s in ids):
        raise ValueError("invalid exclusions")
    return ids


def display_rules(strict=False):
    # An explicit overrides envelope distinguishes an empty exception list from
    # the original emergency withdrawal {}. Never broaden an existing allowlist.
    consents = json.loads(os.environ["AFDIAN_CONSENTS"], object_pairs_hook=unique_object)
    if not isinstance(consents, dict):
        raise ValueError("invalid consent list")
    default_visible = "overrides" in consents
    if default_visible:
        if consents.keys() != {"overrides"} or not isinstance(consents["overrides"], dict):
            raise ValueError("invalid display overrides")
        consents = consents["overrides"]
    excluded = exclusions("AFDIAN_EXCLUDE_IDS", strict or default_visible) if default_visible or consents else set()
    approved = {}
    for uid, policy in consents.items():
        if (not uid or uid != uid.strip() or "," in uid or not isinstance(policy, dict)
                or policy.keys() - FLAGS - {"displayName"}
                or any(type(policy[key]) is not bool for key in FLAGS & policy.keys())):
            raise ValueError("invalid consent")
        if "displayName" in policy and not display(policy["displayName"]):
            raise ValueError("empty alias")
        if uid in excluded or not policy.get("confirmed", default_visible) or policy.get("anonymous"):
            excluded.add(uid)
            continue
        if "displayName" in policy and policy.get("useNickname"):
            raise ValueError("ambiguous name choice")
        if default_visible:
            if policy.get("useNickname") is False and "displayName" not in policy:
                excluded.add(uid)
                continue
            policy = DEFAULT_FIELDS | policy
            if not policy["showTier"]:
                policy["showEffects"] = False
        elif strict and "displayName" not in policy and not policy.get("useNickname"):
            raise ValueError("unconfirmed nickname")
        approved[uid] = policy
    return approved, excluded, default_visible


def plan_ids():
    value = os.environ.get("AFDIAN_PLAN_IDS", "")
    if not value:
        return None
    ids = {s.strip() for s in value.split(",")}
    if any(not s or any(c.isspace() for c in s) for s in ids):
        raise ValueError("invalid plan list")
    if "custom" in ids:
        ids.remove("custom")
        ids.add("")
    return ids


def paid_fen(value):
    if not re.fullmatch(r"[0-9]{1,12}(?:\.[0-9]{1,2})?", str(value)):
        raise ValueError("invalid payment")
    return int(Decimal(str(value)) * 100)


def day(seconds):
    if not re.fullmatch(r"[1-9][0-9]{8,9}", str(seconds)):
        raise ValueError("invalid timestamp")
    return datetime.fromtimestamp(int(seconds), CST).date().isoformat()


def tier_for(order, plans):
    pid = order["plan_id"]
    if pid == "":
        return "custom"
    if not isinstance(pid, str):
        raise ValueError("invalid plan")
    name = display(order.get("plan_name") or plans.get(pid, ""))
    if not name:
        return "unknown"
    return TIERS.get(name, {"label": name})


def credits(orders, sponsors, approved, allowed_plans=None, excluded_orders=frozenset()):
    # fetch_all has already checked unique IDs, page completeness and totals.
    users = {}
    plans = {}
    for sponsor in sponsors:
        users[sponsor["user"]["user_id"]] = sponsor
        for plan in [*sponsor.get("sponsor_plans", []), sponsor.get("current_plan") or {}]:
            if plan.get("plan_id") and plan.get("name"):
                plans[plan["plan_id"]] = plan["name"]

    groups = {}
    for order in orders:
        if order["out_trade_no"] in excluded_orders:
            continue
        if str(order["status"]) != "2" or str(order["product_type"]) != "0":
            continue
        uid = order["user_id"]
        if not isinstance(uid, str) or not uid.strip():
            raise ValueError("missing sponsor")
        if uid not in approved or (allowed_plans is not None and order["plan_id"] not in allowed_plans):
            continue
        amount = paid_fen(order["total_amount"])
        if not amount:
            continue
        groups.setdefault(uid, []).append((order, amount))

    result = []
    for uid, payments in groups.items():
        policy = approved[uid]
        sponsor = users[uid]
        name = display(policy.get("displayName", sponsor["user"].get("name")))
        if not name:
            raise ValueError("invalid sponsor")
        # query-order is newest first. One record per paid order, even on the same day.
        # Never infer a date from a profile timestamp, order number or plan expiry.
        records = []
        for order, _ in reversed(payments):
            stamp = order.get("pay_time") or order.get("create_time")
            records.append(day(stamp) if policy.get("showDates") and stamp else "")
        row = dict(name=name, records=records)
        if policy.get("showAmount"):
            total = sum(amount for _, amount in payments)
            if total > 2**63 - 1:
                raise ValueError("invalid total")
            row["totalFen"] = total
        if policy.get("showTier"):
            tiers = []
            for order, _ in payments:
                tier = tier_for(order, plans)
                if tier not in tiers:
                    tiers.append(tier)
            row["tiers"] = sorted(tiers, key=json.dumps)
        if policy.get("showEffects"):
            latest = tier_for(payments[0][0], plans)
            row["effect"] = latest if isinstance(latest, str) else "unknown"
        result.append(row)
    # Tie-break names by public data only, never by payment order or private ID.
    return sorted(result, key=lambda row: (row["name"], json.dumps(row)))


def snapshot_bytes(rows):
    revision = time.time_ns() // 1_000_000
    generated = datetime.fromtimestamp(revision // 1000, timezone.utc)
    snapshot = dict(schemaVersion=2, revision=revision,
                    generatedAt=generated.strftime("%Y-%m-%dT%H:%M:%SZ"),
                    expiresAt=(generated + timedelta(days=1)).strftime("%Y-%m-%dT%H:%M:%SZ"),
                    sponsors=rows)
    body = json.dumps(snapshot, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    if len(body) > 512 * 1024:
        raise ValueError("oversized snapshot")
    return body


def publish(directory, body):
    target = directory / "sponsors-v2.json"
    temp = None
    try:
        with NamedTemporaryFile(dir=directory, delete=False) as out:
            temp = Path(out.name)
            out.write(body)
            out.flush()
            os.fsync(out.fileno())
        temp.chmod(0o644)
        temp.replace(target)
    finally:
        if temp is not None:
            temp.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, nargs="?", help="existing output directory")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--once", action="store_true", help="write one snapshot and exit")
    mode.add_argument("--check", action="store_true", help="reconcile in memory once without writing a file")
    parser.add_argument("--pages", action="store_true", help="require explicit project, exclusions and name choices")
    args = parser.parse_args()
    user_id = os.environ.get("AFDIAN_USER_ID", "").strip()
    token = os.environ.get("AFDIAN_TOKEN", "").strip()
    if args.check and args.directory is not None:
        parser.error("--check takes no output directory")
    if not args.check and (args.directory is None or not args.directory.is_dir()):
        parser.error("require an existing output directory")
    while True:
        stage = "consent configuration"
        try:
            approved, hidden, default_visible = display_rules(args.pages)
            rows = []
            if default_visible or approved:
                stage = "project scope and exclusions"
                allowed = plan_ids()
                if (args.pages or default_visible) and allowed is None:
                    raise ValueError("missing project scope")
                excluded = exclusions("AFDIAN_EXCLUDE_ORDERS", args.pages or default_visible)
                stage = "Afdian credentials or pagination"
                orders, sponsors = api.fetch_all(user_id, token)
                stage = "order reconciliation"
                if default_visible:
                    for order in orders:
                        uid = order["user_id"]
                        if uid not in hidden:
                            approved.setdefault(uid, DEFAULT_FIELDS)
                rows = credits(orders, sponsors, approved, allowed, excluded)
            stage = "snapshot encoding"
            body = snapshot_bytes(rows)
            if args.check:
                if default_visible and not rows:
                    print("API checked. No visible eligible orders. No file written.")
                elif not approved:
                    print("Empty consent set. No API query. Credentials not verified.")
                elif not default_visible and len(rows) < len(approved):
                    print("Some approvals have no eligible orders. Verify scope, refunds and account IDs privately.")
                    return 1
                else:
                    print("API reconciliation and snapshot checks passed. No file written.")
                return 0
            stage = "local write"
            publish(args.directory, body)
            print("Snapshot written locally", flush=True)
        except Exception as error:
            # Do not print responses, exceptions with request data, or private fields.
            print(f"Sync failed at {stage} ({type(error).__name__}), snapshot unchanged", file=sys.stderr)
            if args.once or args.check:
                return 1
        else:
            if args.once:
                return 0
        time.sleep(900)


if __name__ == "__main__":
    sys.exit(main())
