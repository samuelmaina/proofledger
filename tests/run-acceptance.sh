#!/usr/bin/env bash
# Build (if needed), start the packaged app, and run black-box acceptance tests.
# Usage: tests/run-acceptance.sh
set -uo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JAR="$ROOT_DIR/app/target/app-0.2.0-SNAPSHOT.jar"
JAVA_BIN="java"
if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
  JAVA_BIN="$JAVA_HOME/bin/java"
fi
PORT_MAIN="${QA_PORT_MAIN:-18081}"
PORT_EXTRA="${QA_PORT_EXTRA:-18082}"
PIDS=()
LAST_PID=""
TMP_LOGS="$(mktemp -d)"
EXIT=0

cleanup() {
  for pid in "${PIDS[@]:-}"; do
    kill "$pid" 2>/dev/null || true
    wait "$pid" 2>/dev/null || true
  done
  rm -rf "$TMP_LOGS"
}
trap cleanup EXIT

if [[ ! -f "$JAR" ]]; then
  echo "Jar not found at $JAR. Run 'mvn -B verify' first." >&2
  exit 2
fi

start_app() {
  local port="$1"; shift
  local log="$TMP_LOGS/app-$port.log"
  "$JAVA_BIN" -jar "$JAR" \
    --server.port="$port" \
    --spring.datasource.url="jdbc:h2:mem:qa$port;DB_CLOSE_DELAY=-1;MODE=LEGACY" \
    --spring.datasource.driver-class-name=org.h2.Driver \
    --spring.datasource.username=sa \
    --spring.datasource.password= \
    "$@" >"$log" 2>&1 &
  local pid=$!
  LAST_PID="$pid"
  PIDS+=("$pid")
  for _ in $(seq 1 60); do
    if curl -s -o /dev/null -w '%{http_code}' "http://127.0.0.1:$port/api/v1/currencies" | grep -Eq '^(200|401)$'; then
      return 0
    fi
    if ! kill -0 "$pid" 2>/dev/null; then
      echo "App on port $port exited early:" >&2
      tail -30 "$log" >&2
      return 1
    fi
    sleep 0.5
  done
  echo "App on port $port did not start in time:" >&2
  tail -30 "$log" >&2
  return 1
}

echo "=== Main app (default KES/USD) on port $PORT_MAIN ==="
if ! start_app "$PORT_MAIN"; then
  exit 1
fi
python3 "$ROOT_DIR/tests/acceptance.py" "http://127.0.0.1:$PORT_MAIN"
MAIN_STATUS=$?
[[ $MAIN_STATUS -ne 0 ]] && EXIT=1
# Stop the main app before starting the extra-currency instance.
kill "$LAST_PID" 2>/dev/null || true
wait "$LAST_PID" 2>/dev/null || true

echo
echo "=== Extra currency app (KES,USD,EUR) on port $PORT_EXTRA ==="
if ! start_app "$PORT_EXTRA" --proofledger.enabled-currencies=KES,USD,EUR; then
  exit 1
fi
python3 "$ROOT_DIR/tests/acceptance.py" --extra-currency "http://127.0.0.1:$PORT_EXTRA"
EXTRA_STATUS=$?
[[ $EXTRA_STATUS -ne 0 ]] && EXIT=1
kill "$LAST_PID" 2>/dev/null || true
wait "$LAST_PID" 2>/dev/null || true

echo
echo "=== Invalid currency config must fail startup ==="
INVALID_LOG="$TMP_LOGS/app-invalid.log"
"$JAVA_BIN" -jar "$JAR" \
  --server.port=0 \
  --spring.datasource.url="jdbc:h2:mem:qainvalid;DB_CLOSE_DELAY=-1;MODE=LEGACY" \
  --spring.datasource.driver-class-name=org.h2.Driver \
  --spring.datasource.username=sa \
  --spring.datasource.password= \
  --proofledger.enabled-currencies=KES,JPY >"$INVALID_LOG" 2>&1 &
INVALID_PID=$!
PIDS+=("$INVALID_PID")
INVALID_EXIT=""
for _ in $(seq 1 40); do
  if ! kill -0 "$INVALID_PID" 2>/dev/null; then
    wait "$INVALID_PID"
    INVALID_EXIT=$?
    break
  fi
  sleep 0.5
done
if [[ -z "$INVALID_EXIT" ]]; then
  echo "FAIL invalid config: app kept running with JPY enabled"
  kill "$INVALID_PID" 2>/dev/null || true
  EXIT=1
elif [[ "$INVALID_EXIT" -eq 0 ]]; then
  echo "FAIL invalid config: app exited with status 0"
  EXIT=1
else
  echo "PASS invalid config startup rejected with exit $INVALID_EXIT"
  grep -m1 "invalid or non-2-decimal" "$INVALID_LOG" || true
fi

echo
if [[ $EXIT -eq 0 ]]; then
  echo "ACCEPTANCE RESULT: PASS"
else
  echo "ACCEPTANCE RESULT: FAIL"
fi
exit $EXIT
