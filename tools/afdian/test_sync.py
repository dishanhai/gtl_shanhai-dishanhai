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
            "AFDIAN_CONSENTS": json.dumps({"one": ALL, "two": ALL}),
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

    def test_default_display_queries_without_individual_entries_and_filters_before_totals(self):
        self.configure_pages()
        os.environ.update(AFDIAN_CONSENTS='{"overrides":{}}', AFDIAN_EXCLUDE_ORDERS="refund",
                          AFDIAN_PLAN_IDS="advanced,custom")
        self.fetch.return_value = ([
            order("a", pay_time=MIDNIGHT), order("b", plan_id="", total_amount="1.09"),
            order("refund"), order("unrelated", plan_id="tea"), order("failed", status=1),
        ], [profile(), profile("elsewhere")])
        self.assertEqual(self.check_pages(), 0)
        self.fetch.assert_called_once()
        self.assertEqual(self.run_sync("--once", "--pages"), 0)
        self.assertEqual(self.read()["sponsors"], [{
            "name": "同名", "totalFen": 4100, "records": ["", "2024-01-02"],
            "tiers": ["advanced", "custom"], "effect": "advanced",
        }])

    def test_default_display_respects_vetoes_and_never_reveals_hidden_tier_by_effect(self):
        self.configure_pages()
        os.environ["AFDIAN_EXCLUDE_IDS"] = "excluded"
        overrides = {
            "one": {"displayName": "星光", "showTier": False, "showEffects": True},
            "two": {"showDates": False, "showAmount": False, "showEffects": False},
            "three": {"anonymous": True}, "four": {"confirmed": False},
            "five": {"useNickname": False}, "excluded": {"displayName": "private-alias"},
        }
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"overrides": overrides})
        self.fetch.return_value = ([order(i, user_id=i, pay_time=MIDNIGHT) for i in overrides],
                                   [profile(i) for i in overrides])
        self.assertEqual(self.run_sync("--once", "--pages"), 0)
        self.assertEqual(self.read()["sponsors"], [
            {"name": "同名", "records": [""], "tiers": ["advanced"]},
            {"name": "星光", "records": ["2024-01-02"], "totalFen": 3991},
        ])
        os.environ["AFDIAN_EXCLUDE_IDS"] = "excluded,one,two"
        self.assertEqual(self.check_pages(), 0)
        self.assertEqual(self.run_sync("--once", "--pages"), 0)
        self.assertEqual(self.read()["sponsors"], [])

    def test_bad_overrides_or_missing_exclusions_cannot_enable_default_display(self):
        self.configure_pages()
        for value in ['{"overrides":null}', '{"overrides":{},"one":{}}',
                      '{"overrides":{"one":{"anonymous":"false"}}}', '{"overrides":{"one":{"showTeir":false}}}']:
            os.environ["AFDIAN_CONSENTS"] = value
            self.assertEqual(self.check_pages(), 1)
        os.environ["AFDIAN_CONSENTS"] = '{"overrides":{}}'
        for key in ["AFDIAN_EXCLUDE_IDS", "AFDIAN_EXCLUDE_ORDERS", "AFDIAN_PLAN_IDS"]:
            with patch.dict(os.environ, {key: ""}):
                self.assertEqual(self.check_pages(), 1)
        self.fetch.assert_not_called()

    def test_default_display_never_falls_back_to_a_private_id_or_overwrites_on_query_failure(self):
        self.configure_pages()
        os.environ["AFDIAN_CONSENTS"] = '{"overrides":{}}'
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
        os.environ["AFDIAN_CONSENTS"] = json.dumps({"one": ALL, "other": {"confirmed": True, "displayName": "A"}})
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

    def test_plan_scope_filters_before_aggregation_and_can_clear(self):
        self.fetch.return_value = ([order("new", plan_id="tea"), order("a"), order("b", plan_id="")], [profile()])
        os.environ["AFDIAN_PLAN_IDS"] = "advanced, custom"
        self.assertEqual(self.run_sync("--once"), 0)
        self.assertEqual(self.read()["sponsors"], [{
            "name": "同名", "records": ["", ""], "totalFen": 7982,
            "tiers": ["advanced", "custom"], "effect": "advanced",
        }])
        os.environ["AFDIAN_PLAN_IDS"] = "advanced,"
        self.assertEqual(self.run_sync("--once"), 1)
        os.environ["AFDIAN_PLAN_IDS"] = "other"
        self.assertEqual(self.run_sync("--once"), 0)
        self.assertEqual(self.read()["sponsors"], [])
        self.fetch.return_value = ([], [])
        self.assertEqual(self.run_sync("--once"), 0)
        self.assertEqual(self.read()["sponsors"], [])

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
