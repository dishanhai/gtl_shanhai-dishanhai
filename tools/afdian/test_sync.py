import io
import json
import os
import sys
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

import sync


MIDNIGHT = 1704124800  # 2024-01-02 00:00 in UTC+8
ALL = dict(confirmed=True, showAmount=True, showTier=True, showDates=True, showEffects=True)


def order(number, **fields):
    return {
        "out_trade_no": number, "user_id": "one", "status": 2, "product_type": 0,
        "month": 3, "total_amount": "39.91", "show_amount": "45.00", "plan_id": "advanced",
        "remark": "private-note", "address_phone": "private-phone", **fields,
    }


def profile(uid="one", **fields):
    return {
        "user": {"user_id": uid, "name": "同名", "avatar": "private-avatar"},
        "all_sum_amount": "999.00", "create_time": MIDNIGHT - 1, "last_pay_time": MIDNIGHT,
        "sponsor_plans": [{"plan_id": "advanced", "name": "高级赞助"}],
        "current_plan": {"plan_id": "tea", "name": "请我来杯奶茶"}, **fields,
    }


class CreditsTest(unittest.TestCase):
    def test_identical_names_stay_separate_and_only_paid_sponsorships_count(self):
        orders = [
            order("old", pay_time=MIDNIGHT - 1),
            order("new", user_id="two", total_amount="0.01", pay_time=MIDNIGHT,
                  product_type="0", status="2", plan_id=""),
            order("failed", status=1),
            order("sale", product_type=1),
            order("redeemed", total_amount="0.00", redeem_id="private-code"),
        ]
        self.assertEqual(sync.credits(orders, [profile(), profile("two")], {"one": ALL, "two": ALL}), [
            {"name": "同名", "records": ["2024-01-01"], "totalFen": 3991, "tiers": ["advanced"], "effect": "advanced"},
            {"name": "同名", "records": ["2024-01-02"], "totalFen": 1, "tiers": ["custom"], "effect": "custom"},
        ])

    def test_plan_history_includes_custom_new_and_removed_tiers_without_guessing(self):
        orders = [
            order("a", plan_id="tea"),
            order("b", plan_id="advanced"),
            order("c", plan_id=""),
            order("d", plan_id="next"),
            order("e", plan_id="retired"),
            order("f", plan_id="old", plan_name="MAX赞助"),
            order("g", plan_id="tea"),
        ]
        plans = [{"plan_id": "advanced", "name": "高级赞助"},
                 {"plan_id": "next", "name": "新§\n档位", "desc": "private-description"}]
        row, = sync.credits(orders, [profile(sponsor_plans=plans)], {"one": ALL})
        self.assertEqual(row["totalFen"], 3991 * 7)
        self.assertEqual(row["effect"], "tea")
        self.assertEqual(row["tiers"], ["advanced", "custom", "max", "tea", "unknown", {"label": "新档位"}])

    def test_records_preserve_order_and_repeated_dates_without_inference(self):
        orders = [
            order("199912312359590001", create_time=MIDNIGHT - 1, pay_time=MIDNIGHT),
            order("b", create_time=str(MIDNIGHT)),
            order("199912312359590002"),
            order("c", pay_time=MIDNIGHT - 1),
        ]
        sponsor = profile(first_pay_time=MIDNIGHT - 86401, last_pay_time=MIDNIGHT + 86400)
        row, = sync.credits(orders, [sponsor], {"one": ALL})
        self.assertEqual(row["records"], ["2024-01-01", "", "2024-01-02", "2024-01-02"])

    def test_independent_public_fields_and_no_latest_order_hints(self):
        orders = [order("a", plan_name="新档位", pay_time=MIDNIGHT), order("b", plan_id="tea")]
        for flag, fields in [
            ("showAmount", {"totalFen": 7982}),
            ("showDates", {"records": ["", "2024-01-02"]}),
            ("showTier", {"tiers": ["tea", {"label": "新档位"}]}),
            ("showEffects", {"effect": "unknown"}),
        ]:
            with self.subTest(flag=flag):
                row, = sync.credits(orders, [profile()], {"one": {"confirmed": True, flag: True}})
                self.assertEqual(row, {"name": "同名", "records": ["", ""], **fields})
        orders.append(order("c", user_id="two"))
        policies = {"one": {"confirmed": True, "showTier": True}, "two": {"confirmed": True}}
        self.assertEqual(sync.credits(orders, [profile(), profile("two")], policies),
                         sync.credits(orders[::-1], [profile("two"), profile()], policies))


class SyncTest(unittest.TestCase):
    def setUp(self):
        self.directory = Path(self.enterContext(TemporaryDirectory()))
        self.target = self.directory / "sponsors-v2.json"
        self.enterContext(patch.dict(os.environ, {
            "AFDIAN_USER_ID": "creator", "AFDIAN_TOKEN": "private-token",
            "AFDIAN_EXCLUDE_IDS": "hidden, two ",
            "AFDIAN_EXCLUDE_ORDERS": "",
            "AFDIAN_CONSENTS": json.dumps({"one": dict(ALL, useNickname=True), "two": ALL}),
            "AFDIAN_PLAN_IDS": "",
        }))
        self.fetch = self.enterContext(patch.object(sync.api, "fetch_all"))
        self.sleep = self.enterContext(patch.object(sync.time, "sleep", side_effect=StopIteration))
        self.log = io.StringIO()
        self.enterContext(redirect_stdout(self.log))
        self.enterContext(redirect_stderr(self.log))

    def run_sync(self, *args):
        with patch.object(sys, "argv", ["sync.py", str(self.directory), *args]):
            return sync.main()

    def read(self):
        return json.loads(self.target.read_bytes())

    def configure_pages(self):
        os.environ.update({
            "AFDIAN_CONSENTS": json.dumps({"one": dict(ALL, displayName="private-alias")}),
            "AFDIAN_PLAN_IDS": "advanced",
            "AFDIAN_EXCLUDE_IDS": "none",
            "AFDIAN_EXCLUDE_ORDERS": "none",
        })
        self.fetch.return_value = ([order("private-order")], [profile()])

    def check_pages(self):
        with patch.object(sys, "argv", ["sync.py", "--check", "--pages"]), \
                patch.object(sync, "publish", side_effect=AssertionError) as write:
            result = sync.main()
            write.assert_not_called()
            self.assertNotIn("private-", self.log.getvalue())
            return result

    def test_private_check_uses_same_serializer_without_exporting(self):
        self.configure_pages()
        with patch.object(sync, "snapshot_bytes", wraps=sync.snapshot_bytes) as encode:
            self.assertEqual(self.check_pages(), 0)
            checked = encode.call_args
            self.assertEqual(encode.call_count, 1)
            self.assertFalse(self.target.exists())
            self.assertEqual(self.run_sync("--once", "--pages"), 0)
            self.assertEqual(checked, encode.call_args)
            self.assertEqual(self.read()["sponsors"][0]["name"], "private-alias")
        with patch.object(sync, "snapshot_bytes", side_effect=ValueError("private-encoding")):
            self.assertEqual(self.check_pages(), 1)
        self.fetch.side_effect = sync.api.ApiError("private-credential")
        self.assertEqual(self.check_pages(), 1)

    def test_confirmed_nickname_filters_before_totals_and_hides_optional_fields(self):
        self.configure_pages()
        os.environ.update(AFDIAN_CONSENTS='{"overrides":{"one":{"confirmed":true,"useNickname":true}}}',
                          AFDIAN_EXCLUDE_ORDERS="refund",
                          AFDIAN_PLAN_IDS="advanced,custom")
        self.fetch.return_value = ([
            order("a", pay_time=MIDNIGHT), order("b", plan_id="", total_amount="1.09"),
            order("refund"), order("unrelated", plan_id="tea"), order("failed", status=1),
        ], [profile(), profile("elsewhere")])
        self.assertEqual(self.check_pages(), 0)
        self.fetch.assert_called_once()
        self.assertEqual(self.run_sync("--once", "--pages"), 0)
        actual = self.read()["sponsors"]
        self.assertEqual([row["records"] for row in actual], [["", ""]])
        self.assertTrue(all(set(row) == {"name", "records"} for row in actual))

    def test_confirmed_overrides_respect_vetoes_and_never_reveal_hidden_tier_by_effect(self):
        self.configure_pages()
        os.environ["AFDIAN_EXCLUDE_IDS"] = "excluded"
        overrides = {
            "one": {"confirmed": True, "displayName": "星光", "showTier": False, "showEffects": True},
            "two": {"confirmed": True, "useNickname": True, "showDates": False, "showAmount": False},
            "three": dict(ALL, anonymous=True), "four": {"confirmed": False},
            "five": {"anonymous": True}, "excluded": dict(ALL, displayName="private-alias"),
        }
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"overrides": overrides})
        self.fetch.return_value = ([order(i, user_id=i, pay_time=MIDNIGHT) for i in overrides],
                                   [profile(i) for i in overrides])
        self.assertEqual(self.run_sync("--once", "--pages"), 0)
        actual = self.read()["sponsors"]
        self.assertEqual([row["records"] for row in actual], [[""], [""]])
        self.assertTrue(all(set(row) == {"name", "records"} for row in actual))
        os.environ["AFDIAN_EXCLUDE_IDS"] = "excluded,one,two"
        self.assertEqual(self.check_pages(), 0)
        self.assertEqual(self.run_sync("--once", "--pages"), 0)
        self.assertEqual(self.read()["sponsors"], [])

    def test_bad_overrides_or_missing_exclusions_reject_publication(self):
        self.configure_pages()
        for value in ['{"overrides":null}', '{"overrides":{},"one":{}}',
                      '{"overrides":{"one":{"anonymous":"false"}}}', '{"overrides":{"one":{"showTeir":false}}}']:
            os.environ["AFDIAN_CONSENTS"] = value
            self.assertEqual(self.check_pages(), 1)
        os.environ["AFDIAN_CONSENTS"] = '{"overrides":{"one":{"confirmed":true,"useNickname":true}}}'
        for key in ["AFDIAN_EXCLUDE_IDS", "AFDIAN_EXCLUDE_ORDERS", "AFDIAN_PLAN_IDS"]:
            with patch.dict(os.environ, {key: ""}):
                self.assertEqual(self.check_pages(), 1)
        self.fetch.assert_not_called()

    def test_confirmed_nickname_never_falls_back_to_a_private_id_or_overwrites_on_query_failure(self):
        self.configure_pages()
        os.environ["AFDIAN_CONSENTS"] = '{"overrides":{"one":{"confirmed":true,"useNickname":true}}}'
        self.target.write_bytes(b"previous")
        self.fetch.side_effect = [
            ([order("private-id")], []),
            ([order("private-id")], [profile(user={"user_id": "one", "name": ""})]),
            sync.api.ApiError("private-token"),
        ]
        for _ in range(3):
            self.assertEqual(self.run_sync("--once", "--pages"), 1)
            self.assertEqual(self.target.read_bytes(), b"previous")
        self.assertNotIn("private-", self.log.getvalue())

    def test_pages_refuses_missing_scope_exclusions_and_unconfirmed_nickname(self):
        self.configure_pages()
        for key in ("AFDIAN_PLAN_IDS", "AFDIAN_EXCLUDE_ORDERS", "AFDIAN_EXCLUDE_IDS"):
            for value in ("", " ", "a,", "a b", "a\nb"):
                with self.subTest(key=key, value=value), patch.dict(os.environ, {key: value}):
                    self.assertEqual(self.check_pages(), 1)
                    self.assertEqual(self.run_sync("--once", "--pages"), 1)
        for policy in [ALL, dict(ALL, useNickname=False), dict(ALL, useNickname="true"),
                       dict(ALL, useNickname=True, displayName="private-alias")]:
            os.environ["AFDIAN_CONSENTS"] = json.dumps({"one": policy})
            self.assertEqual(self.check_pages(), 1)
        self.fetch.assert_not_called()
        self.assertFalse(self.target.exists())
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"one": dict(ALL, useNickname=True)})
        self.assertEqual(self.run_sync("--once", "--pages"), 0)
        self.assertEqual(self.read()["sponsors"][0]["name"], "同名")

    def test_check_reports_unmatched_authorization_and_empty_withdrawal(self):
        self.configure_pages()
        os.environ["AFDIAN_PLAN_IDS"] = "other"
        self.assertEqual(self.check_pages(), 1)
        self.assertIn("no eligible orders", self.log.getvalue())
        self.fetch.reset_mock()
        with patch.dict(os.environ, {"AFDIAN_CONSENTS": "{}"}, clear=True):
            self.assertEqual(self.check_pages(), 0)
            self.assertIn("Credentials not verified", self.log.getvalue())
            self.assertEqual(self.run_sync("--pages", "--once"), 0)
        self.assertEqual(self.read()["sponsors"], [])
        self.fetch.assert_not_called()

    def test_once_reconciles_history_and_new_payments_without_leaking_private_fields(self):
        first = [order("private-id"), order("excluded", user_id="two")]
        updated = [order("later", total_amount="6.09", plan_id="tea"), *first]
        self.fetch.side_effect = [(orders, [profile(), profile("two")]) for orders in (first, first, updated)]
        with patch.object(sync.time, "time_ns", return_value=1704124800123456789):
            self.assertEqual(self.run_sync("--once"), 0)
        self.fetch.assert_called_once_with("creator", "private-token")
        snapshot = self.read()
        self.assertEqual(snapshot, {
            "schemaVersion": 2, "revision": 1704124800123,
            "generatedAt": "2024-01-01T16:00:00Z", "expiresAt": "2024-01-02T16:00:00Z",
            "sponsors": [{"name": "同名", "records": [""], "totalFen": 3991,
                          "tiers": ["advanced"], "effect": "advanced"}],
        })
        self.assertEqual(self.run_sync("--once"), 0)
        self.assertEqual(snapshot["sponsors"], self.read()["sponsors"])
        self.assertEqual(self.run_sync("--once"), 0)
        self.assertEqual(self.read()["sponsors"], [{
            "name": "同名", "records": ["", ""],
            "totalFen": 4600, "tiers": ["advanced", "tea"], "effect": "tea",
        }])
        self.assertNotIn("private-", self.log.getvalue())
        self.sleep.assert_not_called()

    def test_opt_in_alias_and_anonymous_or_excluded_veto(self):
        os.environ["AFDIAN_CONSENTS"] = json.dumps({
            "one": {"confirmed": True, "displayName": "星光§\n"},
            "two": ALL, "three": dict(ALL, anonymous=True),
            "four": dict(ALL, confirmed=False), "five": {"showAmount": True},
        })
        users = ["one", "two", "three", "four", "five", "six"]
        self.fetch.return_value = ([order(i, user_id=i, pay_time=MIDNIGHT) for i in users],
                                   [profile(i) for i in users])
        self.assertEqual(self.run_sync("--once"), 0)
        self.assertEqual(self.read()["sponsors"], [{"name": "星光", "records": [""]}])

    def test_withdrawal_clears_snapshot_even_if_upstream_unavailable(self):
        self.target.write_bytes(b"previous")
        for value in ["{}", '{"one":{"confirmed":true,"anonymous":true}}']:
            os.environ["AFDIAN_CONSENTS"] = value
            self.assertEqual(self.run_sync("--once"), 0)
            self.assertEqual(self.read()["sponsors"], [])
        self.fetch.assert_not_called()

    def test_invalid_or_missing_consent_never_publishes_or_logs_config(self):
        self.target.write_bytes(b"previous")
        del os.environ["AFDIAN_CONSENTS"]
        self.assertEqual(self.run_sync("--once"), 1)
        for value in [
            "", "null", "[]", '{"one":null}', '{"one":{"confirmed":1}}',
            '{"one":{"confirmed":true,"confirmed":false}}',
            '{"one":{"confirmed":true},"one":{}}',
            '{"one":{"confirmed":true,"anonymous":"false"}}',
            '{"one":{"confirmed":true,"showTier":null}}',
            '{"one":{"confirmed":true,"displayName":false}}',
            '{"one":{"confirmed":true,"displayName":" "}}',
            '{"one":{"confirmed":true,"private-field":"private-name"}}',
        ]:
            os.environ["AFDIAN_CONSENTS"] = value
            self.assertEqual(self.run_sync("--once"), 1)
        self.assertEqual(self.target.read_bytes(), b"previous")
        self.assertNotIn("private-", self.log.getvalue())
        self.fetch.assert_not_called()

    def test_excluding_refunded_orders_recomputes_only_affected_history(self):
        orders = [
            order("private-refund", plan_id="tea", pay_time=MIDNIGHT),
            order("private-paid", pay_time=MIDNIGHT - 1),
            order("private-other", user_id="other", plan_id="", total_amount="1.00"),
        ]
        self.fetch.return_value = (orders, [profile(), profile("other")])
        os.environ["AFDIAN_CONSENTS"] = json.dumps({
            "one": dict(ALL, useNickname=True), "other": {"confirmed": True, "displayName": "A"}})
        other = {"name": "A", "records": [""]}
        os.environ["AFDIAN_EXCLUDE_ORDERS"] = "private-none, private-refund "
        self.assertEqual(self.run_sync("--once"), 0)
        self.assertEqual(self.read()["sponsors"], [other, {
            "name": "同名", "records": ["2024-01-01"], "totalFen": 3991,
            "tiers": ["advanced"], "effect": "advanced",
        }])
        os.environ["AFDIAN_EXCLUDE_ORDERS"] = "private-refund,private-paid"
        self.assertEqual(self.run_sync("--once"), 0)
        self.assertEqual(self.read()["sponsors"], [other])
        self.assertNotIn("private-", self.log.getvalue())

    def test_plan_scope_filters_before_aggregation_and_mismatch_preserves_snapshot(self):
        self.fetch.return_value = ([order("new", plan_id="tea"), order("a"), order("b", plan_id="")], [profile()])
        os.environ["AFDIAN_PLAN_IDS"] = "advanced, custom"
        self.assertEqual(self.run_sync("--once"), 0)
        self.assertEqual(self.read()["sponsors"], [{
            "name": "同名", "records": ["", ""], "totalFen": 7982,
            "tiers": ["advanced", "custom"], "effect": "advanced",
        }])
        os.environ["AFDIAN_PLAN_IDS"] = "advanced,"
        self.assertEqual(self.run_sync("--once"), 1)
        previous = self.target.read_bytes()
        os.environ["AFDIAN_PLAN_IDS"] = "other"
        self.assertEqual(self.run_sync("--once"), 1)
        self.assertEqual(self.target.read_bytes(), previous)
        self.fetch.return_value = ([], [])
        self.assertEqual(self.run_sync("--once"), 1)
        self.assertEqual(self.target.read_bytes(), previous)

    def test_failure_preserves_snapshot_and_does_not_log_data_or_leave_temp_files(self):
        self.target.write_bytes(b"previous")
        for i, failure in enumerate([
            sync.api.ApiError("private-token"),
            ([order("bad")], []),
            ([order("valid"), order("bad", user_id="")], [profile()]),
            ([order("bad", total_amount="1.001")], [profile()]),
            ([order("bad", pay_time="invalid")], [profile()]),
            ([order("bad")], [profile(user={"user_id": "one", "name": "§\n"})]),
        ]):
            with self.subTest(case=i):
                self.fetch.side_effect = [failure]
                self.assertEqual(self.run_sync("--once"), 1)
                self.assertEqual(self.target.read_bytes(), b"previous")
        self.fetch.side_effect = [([order("valid")], [profile()])]
        with patch.object(Path, "replace", side_effect=PermissionError("private-path")):
            self.assertEqual(self.run_sync("--once"), 1)
        self.assertEqual(self.target.read_bytes(), b"previous")
        self.assertEqual(list(self.directory.iterdir()), [self.target])
        self.assertNotIn("private-", self.log.getvalue())

    def test_poller_recovers_after_failure_and_publishes_next_snapshot(self):
        self.fetch.side_effect = [sync.api.ApiError("private-error"), ([order("retry")], [profile()])]
        self.sleep.side_effect = [None, StopIteration]
        with self.assertRaises(StopIteration):
            self.run_sync()
        self.assertEqual(self.fetch.call_count, 2)
        self.assertEqual(self.read()["sponsors"][0]["totalFen"], 3991)
        self.assertNotIn("private-", self.log.getvalue())


NAME = {"confirmed": True, "useNickname": True}
FULL = dict(NAME, showTier=True, showEffects=True, showAmount=True)


class SponsorContractTest(unittest.TestCase):
    def setUp(self):
        self.folder = Path(self.enterContext(TemporaryDirectory()))
        self.path = self.folder / "sponsors-v2.json"
        self.previous = sync.snapshot_bytes([{"name": "Before", "records": [""]}])
        self.path.write_bytes(self.previous)
        self.enterContext(patch.dict(os.environ, {
            "AFDIAN_EXCLUDE_IDS": "none", "AFDIAN_EXCLUDE_ORDERS": "none",
            "AFDIAN_PLAN_IDS": "advanced", "AFDIAN_CONSENTS": json.dumps({"one": NAME}),
        }, clear=True))
        self.fetch = self.enterContext(patch.object(sync.api, "fetch_all"))
        self.fetch.return_value = ([order("paid")], [profile()])
        self.log = io.StringIO()
        self.enterContext(redirect_stdout(self.log))
        self.enterContext(redirect_stderr(self.log))

    def run_mode(self, check=False, pages=True):
        args = ["sync.py"]
        if pages:
            args.append("--pages")
        args.extend(["--check"] if check else ["--once", str(self.folder)])
        with patch.object(sys, "argv", args):
            return sync.main()

    def rows(self):
        self.assertEqual(self.run_mode(), 0, self.log.getvalue())
        return json.loads(self.path.read_bytes())["sponsors"]

    def reject_replacement(self, pages=True):
        self.path.write_bytes(self.previous)
        self.assertEqual(self.run_mode(check=True, pages=pages), 1)
        self.assertEqual(self.path.read_bytes(), self.previous)
        self.assertEqual(self.run_mode(pages=pages), 1)
        self.assertEqual(self.path.read_bytes(), self.previous)

    def test_unlisted_and_unconfirmed_accounts_are_not_opted_in_by_overrides(self):
        ids = ("one", "two", "three", "four")
        self.fetch.return_value = ([order(i, user_id=i) for i in ids], [profile(i) for i in ids])
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"overrides": {
            "one": {"confirmed": True, "displayName": "Only"},
            "two": {"displayName": "Unconfirmed", "showAmount": True},
            "three": {"useNickname": True}}})
        self.assertEqual(self.rows(), [{"name": "Only", "records": [""]}])

    def test_absent_confirmation_or_empty_envelope_is_not_a_clear_command(self):
        for value in ({"overrides": {}}, {"one": {"useNickname": True}},
                      {"overrides": {"one": {"showTier": True}}}):
            with self.subTest(value=value):
                os.environ["AFDIAN_CONSENTS"] = json.dumps(value)
                self.reject_replacement()

    def test_confirmed_without_a_name_choice_cannot_fall_back_to_nickname(self):
        for policy in ({"confirmed": True}, {"confirmed": True, "useNickname": False}):
            for pages in (False, True):
                with self.subTest(policy=policy, pages=pages):
                    os.environ["AFDIAN_CONSENTS"] = json.dumps({"one": policy})
                    self.reject_replacement(pages)

    def test_conflicting_catalog_after_refund_is_unknown_in_either_order(self):
        os.environ.update(AFDIAN_CONSENTS=json.dumps({"one": FULL}), AFDIAN_EXCLUDE_IDS="two",
                          AFDIAN_EXCLUDE_ORDERS="refund")
        bills = [order("paid", total_amount="65.99"), order("refund", total_amount="0.01")]
        other = profile("two", sponsor_plans=[{"plan_id": "advanced", "name": "MAX赞助"}])
        for people in ([profile(), other], [other, profile()]):
            with self.subTest(first=people[0]["user"]["user_id"]):
                self.fetch.return_value = (bills, people)
                self.assertEqual(self.rows(), [{"name": "同名", "records": [""], "totalFen": 6599,
                                                "tiers": ["unknown"], "effect": "unknown"}])

    def test_catalog_cannot_borrow_another_accounts_max_or_resolve_self_conflict(self):
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"one": FULL})
        high = {"plan_id": "advanced", "name": "MAX赞助"}
        for people in ([profile(sponsor_plans=[]), profile("two", current_plan=high)],
                       [profile(current_plan=high)]):
            self.fetch.return_value = ([order("paid")], people)
            self.assertEqual(self.rows()[0]["tiers"], ["unknown"])

    def test_direct_order_label_disagrees_with_catalog_and_blocks_inferred_max(self):
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"one": FULL})
        person = profile(sponsor_plans=[{"plan_id": "advanced", "name": "MAX赞助"}])
        bills = [order("new", total_amount="65.98"), order("old", plan_name="高级赞助", total_amount="0.01")]
        self.fetch.return_value = (bills, [person])
        self.assertEqual(self.rows(), [{"name": "同名", "records": ["", ""], "totalFen": 6599,
                                        "tiers": ["advanced", "unknown"], "effect": "unknown"}])

    def test_invalid_order_label_does_not_fall_back_to_catalog_max(self):
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"one": FULL})
        person = profile(sponsor_plans=[{"plan_id": "advanced", "name": "MAX赞助"}])
        self.fetch.return_value = ([order("paid", plan_name="§")], [person])
        self.assertEqual(self.rows()[0]["tiers"], ["unknown"])

    def test_consistent_catalog_and_public_amount_are_separate_signals(self):
        person = profile(sponsor_plans=[{"plan_id": "advanced", "name": "MAX赞助"}])
        self.fetch.return_value = ([order("paid", total_amount="65.99")], [person])
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"one": dict(FULL, showAmount=False)})
        self.assertEqual(self.rows(), [{"name": "同名", "records": [""], "tiers": ["max"], "effect": "max"}])

    def test_explicit_order_tier_and_authorized_total_are_independent(self):
        for amount, fen in (("65.99", 6599), ("66.00", 6600), ("66.01", 6601)):
            self.fetch.return_value = ([order("paid", plan_name="MAX赞助", total_amount=amount)], [profile()])
            for wrapped in (True, False):
                for disclose in (True, False):
                    policy = {"one": dict(FULL, showAmount=disclose)}
                    os.environ["AFDIAN_CONSENTS"] = json.dumps({"overrides": policy} if wrapped else policy)
                    expected = {"name": "同名", "records": [""], "tiers": ["max"], "effect": "max"}
                    if disclose:
                        expected["totalFen"] = fen
                    self.assertEqual(self.rows(), [expected])

    def test_amount_only_does_not_enable_tier_or_effect(self):
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"one": dict(FULL, showTier=False)})
        self.fetch.return_value = ([order("paid", total_amount="66.00", plan_name="MAX赞助")], [profile()])
        self.assertEqual(self.rows(), [{"name": "同名", "records": [""], "totalFen": 6600}])

    def test_unexplained_empty_rejects_both_check_and_write_even_in_fresh_directory(self):
        for bills in ([], [order("bad", status=1)], [order("zero", total_amount="0")],
                      [order("other", plan_id="tea")], [order("unknown", user_id="two")]):
            with self.subTest(bills=bills):
                self.fetch.return_value = (bills, [profile()] if bills else [])
                self.reject_replacement()
        with TemporaryDirectory() as empty:
            self.folder = Path(empty)
            self.fetch.return_value = ([], [])
            self.assertEqual(self.run_mode(), 1)
            self.assertEqual(list(self.folder.iterdir()), [])

    def test_refund_must_explain_each_missing_authorization_to_clear(self):
        os.environ.update(AFDIAN_CONSENTS=json.dumps({"one": NAME, "two": NAME}),
                          AFDIAN_EXCLUDE_ORDERS="x,y")
        for second in ([], [order("y", user_id="two", plan_id="tea")],
                       [order("y", user_id="two", status=1)]):
            self.fetch.return_value = ([order("x"), *second], [profile(), profile("two")])
            self.reject_replacement()
        self.fetch.return_value = ([order("x"), order("y", user_id="two")], [profile(), profile("two")])
        self.assertEqual(self.run_mode(check=True), 0)
        self.assertEqual(self.rows(), [])

    def test_explicit_empty_and_full_veto_remain_offline_withdrawals(self):
        self.fetch.side_effect = AssertionError("no upstream lookup during withdrawal")
        for rules in ({}, {"one": {"anonymous": True}}, {"one": {"confirmed": False}}):
            os.environ["AFDIAN_CONSENTS"] = json.dumps(rules)
            self.assertEqual(self.run_mode(check=True), 0)
            self.assertEqual(self.rows(), [])

    def test_poller_retains_exact_bytes_then_recovers_after_unexplained_zero(self):
        self.fetch.side_effect = [([], []), ([order("valid")], [profile()])]
        seen = []

        def tick(seconds):
            seen.append(self.path.read_bytes())
            if len(seen) == 2:
                raise StopIteration

        with patch.object(sys, "argv", ["sync.py", "--pages", str(self.folder)]), \
                patch.object(sync.time, "sleep", side_effect=tick), self.assertRaises(StopIteration):
            sync.main()
        self.assertEqual(seen[0], self.previous)
        self.assertEqual(json.loads(seen[1])["sponsors"], [{"name": "同名", "records": [""]}])
