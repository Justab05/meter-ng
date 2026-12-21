#!/usr/bin/env bash
# End-to-end check against a running Meter NG server.
# Usage: ADMIN_KEY=... ./scripts/smoke-test.sh https://your-server.example
set -euo pipefail

BASE_URL="${1:-}"
if [ -z "$BASE_URL" ]; then
  echo "Usage: ADMIN_KEY=<admin key> $0 <base_url>" >&2
  exit 2
fi
if [ -z "${ADMIN_KEY:-}" ]; then
  echo "ADMIN_KEY is not set. It is needed to delete the test users afterwards." >&2
  exit 2
fi
BASE_URL="${BASE_URL%/}"

PY="$(command -v python3 || true)"
if [ -z "$PY" ]; then
  echo "python3 is required to read JSON in this script." >&2
  exit 2
fi

json() { "$PY" -c "import json,sys;d=json.load(sys.stdin);print(d$1)"; }

pass() { printf 'PASS  %s\n' "$1"; }
fail() { printf 'FAIL  %s\n' "$1" >&2; exit 1; }

USER_A=""
USER_B=""
cleanup() {
  if [ -n "$USER_A" ]; then
    curl -s -o /dev/null -X DELETE "$BASE_URL/admin/user/$USER_A" -H "x-admin-key: $ADMIN_KEY" || true
  fi
  if [ -n "$USER_B" ]; then
    curl -s -o /dev/null -X DELETE "$BASE_URL/admin/user/$USER_B" -H "x-admin-key: $ADMIN_KEY" || true
  fi
}
trap cleanup EXIT

echo "Meter NG smoke test against $BASE_URL"
echo

HEALTH="$(curl -sS "$BASE_URL/health")"
[ "$(printf '%s' "$HEALTH" | json "['ok']")" = "True" ] || fail "health did not return ok: $HEALTH"
pass "health"

DEVICE_A="$(printf 'meter-ng-smoke-a-%s' "$RANDOM$RANDOM" | sha256sum | cut -d' ' -f1)"
DEVICE_B="$(printf 'meter-ng-smoke-b-%s' "$RANDOM$RANDOM" | sha256sum | cut -d' ' -f1)"

REG_A="$(curl -sS -X POST "$BASE_URL/register" -H 'content-type: application/json' \
  -d "{\"device_hash\":\"$DEVICE_A\",\"app_version\":\"smoke\",\"consent\":true}")"
USER_A="$(printf '%s' "$REG_A" | json "['user_id']")"
CODE_A="$(printf '%s' "$REG_A" | json "['referral_code']")"
[ -n "$USER_A" ] || fail "register A returned no user_id: $REG_A"
pass "register A ($USER_A, code $CODE_A)"

REG_A2="$(curl -sS -X POST "$BASE_URL/register" -H 'content-type: application/json' \
  -d "{\"device_hash\":\"$DEVICE_A\",\"app_version\":\"smoke\",\"consent\":true}")"
USER_A2="$(printf '%s' "$REG_A2" | json "['user_id']")"
[ "$USER_A2" = "$USER_A" ] || fail "second register returned a different user id: $USER_A2 != $USER_A"
pass "register is idempotent for the same device hash"

REG_B="$(curl -sS -X POST "$BASE_URL/register" -H 'content-type: application/json' \
  -d "{\"device_hash\":\"$DEVICE_B\",\"app_version\":\"smoke\",\"consent\":true}")"
USER_B="$(printf '%s' "$REG_B" | json "['user_id']")"
[ -n "$USER_B" ] || fail "register B returned no user_id: $REG_B"
pass "register B ($USER_B)"

REFERRAL="$(curl -sS -X POST "$BASE_URL/referral/apply" -H 'content-type: application/json' \
  -d "{\"user_id\":\"$USER_B\",\"code\":\"$CODE_A\"}")"
BONUS="$(printf '%s' "$REFERRAL" | json "['bonus_days']")"
[ "$BONUS" = "3" ] || fail "referral apply did not add 3 days: $REFERRAL"
pass "referral apply (+$BONUS trial days)"

STATUS="$(curl -sS "$BASE_URL/referral/status/$USER_A")"
JOINED="$(printf '%s' "$STATUS" | json "['joined']")"
[ "$JOINED" = "1" ] || fail "referral status shows joined=$JOINED, expected 1: $STATUS"
pass "referral status counts the join"

USER_B_STATUS="$(curl -sS "$BASE_URL/user/$USER_B")"
PLAN="$(printf '%s' "$USER_B_STATUS" | json "['status']")"
[ "$PLAN" = "trial" ] || fail "user B is not on trial: $USER_B_STATUS"
pass "user status ($PLAN)"

ADMIN="$(curl -sS "$BASE_URL/admin/stats" -H "x-admin-key: $ADMIN_KEY")"
TOTAL="$(printf '%s' "$ADMIN" | json "['users']['total']")"
[ -n "$TOTAL" ] || fail "admin stats failed (check ADMIN_KEY): $ADMIN"
pass "admin stats reachable (users: $TOTAL)"

echo
echo "All smoke checks passed. Test users are deleted on exit."
