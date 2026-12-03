#!/usr/bin/env bash
# Rolling update with a match stream open: the stream must drop, reconnect (like a browser:
# Last-Event-ID after the retry delay) to the new backend pod, and deliver every event
# exactly once, with the score unchanged. Proves GET /live never re-simulates.
#
#   scripts/rollout-check.sh http://localhost:3000
#
# Needs the release from kind-up.sh with a match duration long enough to outlast a rollout
# (default 60 s; the check refuses anything under 45 s).
# Env: CLUSTER, RELEASE, NAMESPACE, KUBECTL (as kind-up.sh); SEED (4242).
set -euo pipefail
source "$(dirname "$0")/lib.sh"

BASE="${1:?usage: rollout-check.sh <base-url>, e.g. http://localhost:3000}"
BASE="${BASE%/}"
SEED="${SEED:-4242}"
DEPLOY="deploy/${RELEASE}-backend"
WORK="$(make_workdir)"
trap 'status=$?; kill $(jobs -p) 2>/dev/null || true; rm -rf "$WORK"; [ $status -eq 0 ] || debug_dump; exit $status' EXIT

require curl kind "$KUBECTL"
cluster_exists || die "no kind cluster '$CLUSTER': run scripts/kind-up.sh first"

field()   { sed -n "s/.*\"$1\":\"\{0,1\}\([^\",}]*\).*/\1/p" | head -1; }
objects() { tr '{' '\n'; }
api()     { curl -sf --max-time 30 -H 'Content-Type: application/json' "$@"; }

step "Setup"
duration=$(k get configmap "${RELEASE}-backend" -o jsonpath='{.data.EUCUP_STREAM_MATCH_DURATION}')
case "$duration" in
  *ms) seconds=$(( ${duration%ms} / 1000 )) ;;
  *s)  seconds=${duration%s} ;;
  *m)  seconds=$(( ${duration%m} * 60 )) ;;
  *h)  seconds=$(( ${duration%h} * 3600 )) ;;
  *)   seconds=0 ;;
esac
[ "$seconds" -ge 45 ] || die "match duration is '$duration'; the rollout needs a match of at least 45 s (default 60s)"
ok "match duration $duration"

tid=$(api -X POST --data "{\"name\":\"Rollout Cup\",\"seed\":$SEED}" "$BASE/api/tournaments" | field id)
user=$(api "$BASE/api/clubs?tournamentId=$tid" | objects | grep '"userManaged":true' | field id)
match=$(api "$BASE/api/tournaments/$tid/bracket" | objects | grep -E "\"(home|away)ClubId\":$user[,}]" | field id)
played=$(api -X POST "$BASE/api/matches/$match/kickoff")
score="$(field homeScore <<<"$played")-$(field awayScore <<<"$played")"
stored=$(api "$BASE/api/matches/$match/events" | objects | grep -c '"eventType"')
old_pods=$(k get pods -l app.kubernetes.io/component=backend -o jsonpath='{.items[*].metadata.name}')
ok "match $match kicked off: $score, $stored events; backend pod(s): $old_pods"

# Watch like EventSource: on any drop or error, wait the retry delay and reconnect with the
# last event id seen. Each connection's output goes to its own file.
watch() {
  local n=0 last="" code
  while :; do
    n=$((n + 1))
    local args=(-sN -H 'Accept: text/event-stream' --max-time 180 -o "$WORK/part.$n" -w '%{http_code}')
    [ -n "$last" ] && args+=(-H "Last-Event-ID: $last")
    code=$(curl "${args[@]}" "$BASE/api/matches/$match/live" || true)
    echo "connection $n: HTTP $code, resumed after '${last:-none}', $(grep -c '^event:match-event' "$WORK/part.$n" 2>/dev/null || echo 0) events" >> "$WORK/connections"
    grep -q '^event:match-end' "$WORK/part.$n" 2>/dev/null && return 0
    last=$(cat "$WORK"/part.* 2>/dev/null | sed -n 's/^id://p' | tail -1)
    [ "$n" -lt 30 ] || return 1
    sleep 2
  done
}

step "Stream open, then roll the backend"
watch &
watcher=$!
until cat "$WORK"/part.* 2>/dev/null | grep -q '^event:match-event'; do sleep 0.5; done
ok "stream delivering events"
k rollout restart "$DEPLOY"
k rollout status "$DEPLOY" --timeout 180s
# Pods not being deleted. (A terminating pod is still phase Running during its preStop sleep
# and graceful shutdown, so the phase alone doesn't tell old from new.)
live_backend_pods() {
  k get pods -l app.kubernetes.io/component=backend \
    -o custom-columns=NAME:.metadata.name,DELETING:.metadata.deletionTimestamp --no-headers \
    | awk '$2 == "<none>" {print $1}' | xargs
}
new_pods=$(live_backend_pods)
for p in $old_pods; do grep -qw "$p" <<<"$new_pods" && die "old pod $p wasn't replaced"; done
ok "rolled: $old_pods -> $new_pods (old pod terminating)"

step "Stream resumes"
wait "$watcher" || die "stream never reached match-end: $(cat "$WORK/connections")"
sed 's/^/    /' "$WORK/connections"
connections=$(wc -l < "$WORK/connections")
[ "$connections" -ge 2 ] || die "the stream never dropped: the rollout finished after the match ended (lengthen the match)"

ids=$(cat $(ls "$WORK"/part.* | sort -t. -k2 -n) | awk '/^id:/{id=substr($0,4)} /^event:match-event/{print id}')
expected=$(seq 0 $((stored - 1)))
[ "$ids" = "$expected" ] || die "events not delivered exactly once in order: got [$(tr '\n' ' ' <<<"$ids")]"
ok "all $stored events exactly once, in order, across $connections connections"

end=$(cat "$WORK"/part.* | grep -A1 '^event:match-end' | grep '^data:')
[ "$(field homeScore <<<"$end")-$(field awayScore <<<"$end")" = "$score" ] || die "match-end score changed: $end (was $score)"
after=$(api "$BASE/api/matches/$match")
[ "$(field homeScore <<<"$after")-$(field awayScore <<<"$after")" = "$score" ] || die "stored score changed: $after"
[ "$(api "$BASE/api/matches/$match/events" | objects | grep -c '"eventType"')" = "$stored" ] || die "stored events changed"
for p in $old_pods; do k get pod "$p" > /dev/null 2>&1 && die "old pod $p still exists after the match"; done
ok "score $score unchanged; events unchanged; the old pod is gone, so the new one finished the stream"

echo
echo "rollout-check: all green"
