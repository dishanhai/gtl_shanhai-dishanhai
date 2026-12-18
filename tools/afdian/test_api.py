import io
import json
import traceback
import unittest
from http.client import HTTPResponse
from unittest.mock import Mock, patch

import api


def response(data, status=200, extra_length=0):
    body = data if isinstance(data, bytes) else json.dumps(data).encode()
    headers = (f"HTTP/1.1 {status} test\r\nContent-Length: {len(body) + extra_length}\r\n"
               "Location: https://example.invalid/\r\n\r\n")
    socket = Mock()
    socket.makefile.return_value = io.BytesIO(headers.encode() + body)
    res = HTTPResponse(socket)
    res.begin()
    return res


def page(count, pages, *rows):
    return response({"ec": 200, "data": {"total_count": count, "total_page": pages, "list": rows}})


class AfdianApiTest(unittest.TestCase):
    def setUp(self):
        self.https = self.enterContext(patch.object(api, "HTTPSConnection"))
        self.conn = self.https.return_value

    def test_documented_signature(self):
        body = api._signed_body("abc", "123", '{"a":333}', 1624339905)
        self.assertEqual(json.loads(body), {
            "user_id": "abc", "params": '{"a":333}', "ts": 1624339905,
            "sign": "a4acc28b81598b7e5d84ebdc3e91710c",
        })

    def test_complete_pagination_deduplicates_by_id_and_preserves_whole_rows(self):
        a = {"out_trade_no": "a", "user_id": "x", "total_amount": "15.01"}
        b = {"out_trade_no": "b", "user_id": "x"}
        x = {"user": {"user_id": "x", "name": "same"}, "sponsor_plans": [{"name": "tea"}]}
        y = {"user": {"user_id": "y", "name": "same"}}
        self.conn.getresponse.side_effect = [
            page(2, 2, a), page(2, 2, a, b), page(2, 2, x), page(2, 2, x, y),
        ]
        self.assertEqual(api.fetch_all("creator", "secret"), ([a, b], [x, y]))
        self.assertEqual(self.https.call_count, 4)
        for index, call in enumerate(self.conn.request.call_args_list):
            self.assertEqual(self.https.call_args_list[index].args, ("afdian.com",))
            self.assertEqual(self.https.call_args_list[index].kwargs["timeout"], 15)
            method, path, body, headers = call.args
            self.assertEqual(method, "POST")
            self.assertEqual(path, "/api/open/query-" + ("order" if index < 2 else "sponsor"))
            self.assertEqual(headers["Content-Type"], "application/json")
            self.assertNotIn(b"secret", body)
            self.assertEqual(json.loads(json.loads(body)["params"]), {"page": index % 2 + 1})
        self.assertEqual(self.conn.close.call_count, 4)

    def test_empty_lists(self):
        self.conn.getresponse.side_effect = [page(0, 0), page(0, 1)]
        self.assertEqual(api.fetch_all("creator", "secret"), ([], []))

    def test_no_request_with_missing_credentials(self):
        for credentials in [("", "token"), ("id", " "), ("id", None)]:
            with self.assertRaises(api.ApiError):
                api.fetch_all(*credentials)
        self.https.assert_not_called()

    def test_partial_inconsistent_or_invalid_pages_abort_the_entire_snapshot(self):
        a, b = {"out_trade_no": "a"}, {"out_trade_no": "b"}
        for i, pages in enumerate([
            [page(2, 2, a), page(2, 2, a)],
            [page(2, 2, a), page(2, 2)],
            [page(2, 2, a), page(3, 2, b)],
            [page(2, 2, a), page(2, 3, b)],
            [page(1, 1, a, dict(a, status=2))],
            [page(1, 1, {})],
            [page(True, 1, a)],
            [page(1, 0, a)],
            [page(1, 1, a), page(1, 1, {"user": {}})],
            [page(1, 1, a), response({"ec": 400005})],
        ]):
            with self.subTest(case=i), self.assertRaises(api.ApiError):
                self.conn.getresponse.side_effect = pages
                api.fetch_all("creator", "secret")

    def test_network_and_payload_failures_are_bounded_and_redacted(self):
        token = "server-secret"
        with patch.object(api, "_PAGE_BYTES", 120):
            for i, failure in enumerate([
                response(b"secret", 302), response(b"secret", 500),
                response({"ec": 400005, "data": {"debug": "secret"}}),
                response(b"secret"), response(b"x" * 121),
                response({"ec": 200, "data": {"total_count": 0, "total_page": 0, "list": []}}, extra_length=1),
                TimeoutError("secret"),
            ]):
                with self.subTest(case=i):
                    self.conn.reset_mock()
                    self.conn.getresponse.side_effect = [failure]
                    try:
                        api.fetch_all("creator", token)
                    except api.ApiError:
                        self.assertNotIn("secret", traceback.format_exc())
                    else:
                        self.fail("Expected an API failure")
                    self.conn.request.assert_called_once()
                    self.conn.close.assert_called_once()
