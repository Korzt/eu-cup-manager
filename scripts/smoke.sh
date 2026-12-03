#!/usr/bin/env bash
# End-to-end smoke test through the frontend URL, so nginx's proxying and SSE handling are
# tested along with the backend and database. Works against kind or Compose:
#
#   scripts/smoke.sh http://localhost:3000
#
# Steps: health; create a tournament (32 clubs, 16 R32 matches); kick off the user's match;
# the live stream delivers a first event quickly (not buffered until the end) and then
# match-end with the stored score. Any failure exits non-zero with a clear message (and a
# cluster debug dump when the kind cluster exists).
#
# Env: FIRST_EVENT_TIMEOUT (10 s), MATCH_END_TIMEOUT (150 s: covers the default 60 s match),
#      SMOKE_SEED (2026).
# Needs: curl.
set -euo pipefail
source "$(dirname "$0")/lib.sh"

BASE="${1:?usage: smoke.sh <base-url>, e.g. http://localhost:3000}"
BASE="${BASE%/}"
FIRST_EVENT_TIMEOUT="${FIRST_EVENT_TIMEOUT:-10}"
MATCH_END_TIMEOUT="${MATCH_END_TIMEOUT:-150}"
SMOKE_SEED="${SMOKE_SEED:-2026}"
WORK="$(make_workdir)"
trap 'status=$?; kill $(jobs -p) 2>/dev/null || true; rm -rf "$WORK"; [ $status -eq 0 ] || debug_dump; exit $status' EXIT

require curl

# HTTP helpers. They run in the current shell, not in $(...), so STATUS and REPLY survive.
call() { # call METHOD PATH [BODY] -> STATUS, REPLY
  local method="$1" path="$2" body="${3:-}"
  local args=(-s -o "$WORK/response" -w '%{http_code}' -X "$method" -H 'Content-Type: application/json' --max-time 30)
  [ -n "$body" ] && args+=(--data "$body")
  STATUS=$(curl "${args[@]}" "$BASE$path") || die "$method $path: no response from $BASE"
  REPLY=$(cat "$WORK/response")
}
expect() { # expect WANT METHOD PATH [BODY] -> REPLY; fails unless the status is WANT
  local want="$1"; shift
  call "$@"
  [ "$STATUS" = "$want" ] || die "$1 $2: HTTP $STATUS (want $want): $REPLY"
}
# Minimal JSON field access (flat objects; avoids depending on jq)
field()   { sed -n "s/.*\"$1\":\"\{0,1\}\([^\",}]*\).*/\1/p" | head -1; }
objects() { tr '{' '\n'; } # one JSON object per line

step "Health"
expect 200 GET /api/health
grep -q '"up"' <<<"$REPLY" || die "/api/health didn't report up: $REPLY"
ok "/api/health"

step "Tournament"
expect 201 POST /api/tournaments "{\"name\":\"Smoke Cup\",\"seed\":$SMOKE_SEED,\"userClubIndex\":0}"
tid=$(field id <<<"$REPLY")
[ -n "$tid" ] || die "no tournament id in: $REPLY"
ok "created tournament $tid (seed $SMOKE_SEED)"

expect 200 GET "/api/clubs?tournamentId=$tid"
nclubs=$(objects <<<"$REPLY" | grep -c '"shortName"' || true)
[ "$nclubs" = 32 ] || die "expected 32 clubs, got $nclubs"
user=$(objects <<<"$REPLY" | grep '"userManaged":true' | field id)
[ -n "$user" ] || die "no user-managed club"
ok "32 clubs; user manages club $user"

expect 200 GET "/api/tournaments/$tid/bracket"
nr32=$(objects <<<"$REPLY" | grep -c '"round":"R32"' || true)
[ "$nr32" = 16 ] || die "expected 16 R32 matches, got $nr32"
match=$(objects <<<"$REPLY" | grep -E "\"(home|away)ClubId\":$user[,}]" | field id)
[ -n "$match" ] || die "no R32 match for club $user"
ok "16 R32 matches; user's match is $match"

step "Kick-off"
call GET "/api/matches/$match/live"
[ "$STATUS" = 409 ] || die "GET /live before kickoff: HTTP $STATUS (want 409)"
ok "live before kickoff: 409"
expect 200 POST "/api/matches/$match/kickoff"
[ "$(field status <<<"$REPLY")" = COMPLETED ] || die "kickoff didn't complete the match: $REPLY"
home=$(field homeScore <<<"$REPLY"); away=$(field awayScore <<<"$REPLY")
ok "kicked off: $home-$away"

step "Live stream"
stream="$WORK/stream"
start=$(date +%s)
curl -sN --max-time "$MATCH_END_TIMEOUT" -H 'Accept: text/event-stream' -o "$stream" "$BASE/api/matches/$match/live" &
curl_pid=$!

# A first event quickly: proves the proxy isn't buffering the stream until the end
until grep -q '^event:match-event' "$stream" 2>/dev/null; do
  kill -0 "$curl_pid" 2>/dev/null || die "stream closed before any match-event: $(cat "$stream" 2>/dev/null)"
  [ $(( $(date +%s) - start )) -lt "$FIRST_EVENT_TIMEOUT" ] || die "no match-event within ${FIRST_EVENT_TIMEOUT}s"
  sleep 0.5
done
first=$(( $(date +%s) - start ))
ok "first match-event after ${first}s"

wait "$curl_pid" || true
events=$(grep -c '^event:match-event' "$stream" || true)
grep -q '^event:match-end' "$stream" || die "no match-end within ${MATCH_END_TIMEOUT}s ($events events received)"
total=$(( $(date +%s) - start ))
[ "$total" -gt "$first" ] || die "match-end arrived with the first event: the stream looks buffered"
end=$(grep -A1 '^event:match-end' "$stream" | grep '^data:')
end_score="$(field homeScore <<<"$end")-$(field awayScore <<<"$end")"
[ "$end_score" = "$home-$away" ] || die "match-end score $end_score != stored $home-$away"
ok "$events events over ${total}s; match-end $end_score matches the stored result"

expect 200 GET "/api/matches/$match/events"
stored=$(objects <<<"$REPLY" | grep -c '"eventType"' || true)
[ "$stored" = "$events" ] || die "stream sent $events events, $stored stored"
ok "stream matches the $stored stored events"

echo
echo "smoke: all green ($BASE)"
