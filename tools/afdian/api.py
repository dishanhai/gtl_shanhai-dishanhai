"""Server-only Afdian queries. Never publish the returned private records."""

import hashlib
import json
import time
from contextlib import closing
from http.client import HTTPException, HTTPSConnection


_PAGE_BYTES = 4 * 1024 * 1024
_ORDER = "/api/open/query-order"
_SPONSOR = "/api/open/query-sponsor"


class ApiError(RuntimeError):
    """Safe to log without the upstream response, request, or credentials."""


def _signed_body(user_id: str, token: str, params: str, ts: int) -> bytes:
    # https://guide.afdian.com/creator/developer requires the exact params string.
    message = f"{token}params{params}ts{ts}user_id{user_id}"
    sign = hashlib.md5(message.encode()).hexdigest()
    return json.dumps(dict(user_id=user_id, params=params, ts=ts, sign=sign)).encode()


def _page(path: str, user_id: str, token: str, page: int) -> dict:
    params = json.dumps({"page": page}, separators=(",", ":"))
    try:
        body = _signed_body(user_id, token, params, int(time.time()))
        with closing(HTTPSConnection("afdian.com", timeout=15)) as conn:
            conn.request("POST", path, body, {"Content-Type": "application/json"})
            with conn.getresponse() as response:
                if response.status != 200:  # Includes redirects. Never forward a signature.
                    raise ApiError("Afdian HTTP request rejected")
                raw = response.read(_PAGE_BYTES + 1)
                if len(raw) > _PAGE_BYTES or response.length:
                    raise ApiError("Oversized or truncated Afdian response")
        result = json.loads(raw.decode("utf-8"))
    except (HTTPException, OSError, ValueError, RecursionError):
        raise ApiError("Afdian connection or JSON decoding failed") from None

    if not isinstance(result, dict) or result.get("ec") != 200 or not isinstance(result.get("data"), dict):
        raise ApiError("Afdian API rejected the query or returned invalid data")
    return result["data"]


def _collect(path: str, user_id: str, token: str) -> list[dict]:
    rows = {}
    page = 1
    while True:
        data = _page(path, user_id, token, page)
        count, pages, items = data.get("total_count"), data.get("total_page"), data.get("list")
        if (type(count) is not int or count < 0 or type(pages) is not int
                or not 0 <= pages <= 10_000 or not isinstance(items, list)
                or (count and (not pages or not items)) or (not count and pages > 1)):
            raise ApiError("Invalid Afdian pagination")
        if page == 1:
            totals = count, pages
        elif totals != (count, pages):
            raise ApiError("Afdian totals changed during sync")

        for row in items:
            if not isinstance(row, dict):
                raise ApiError("Invalid Afdian record")
            if path == _ORDER:
                key = row.get("out_trade_no")
            else:
                user = row.get("user")
                key = user.get("user_id") if isinstance(user, dict) else None
            if not isinstance(key, str) or not key or key != key.strip():
                raise ApiError("Missing or malformed Afdian record identifier")
            if rows.setdefault(key, row) != row:
                raise ApiError("Conflicting Afdian records")
        if page >= pages:
            break
        page += 1
    # A new payment can shift records across page boundaries. Never publish gaps.
    if len(rows) != count:
        raise ApiError("Incomplete Afdian snapshot")
    return list(rows.values())


def fetch_all(user_id: str, token: str) -> tuple[list[dict], list[dict]]:
    """Return all orders and sponsors in API order, or fail the whole sync."""
    if not all(isinstance(s, str) and s.strip() for s in (user_id, token)):
        raise ApiError("Missing Afdian credentials")
    return _collect(_ORDER, user_id, token), _collect(_SPONSOR, user_id, token)
