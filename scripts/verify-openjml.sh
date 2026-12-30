#!/usr/bin/env bash
set -euo pipefail

STRICT=0
if [[ "${1:-}" == "--strict" ]]; then
  STRICT=1
fi

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET="$ROOT_DIR/ledger-domain/src/main/java/dev/proofledger/domain/LedgerLaws.java"
OPENJML="${OPENJML_HOME:-$ROOT_DIR/.tools/openjml}/openjml"

if [[ ! -x "$OPENJML" ]]; then
  if [[ "$STRICT" -eq 1 ]]; then
    echo "OpenJML 21.0.30 is required in strict mode but was not found at $OPENJML." >&2
    echo "Install OpenJML 21.0.30 and set OPENJML_HOME, or place it in .tools/openjml." >&2
    exit 1
  fi
  echo "OpenJML not found at $OPENJML; skipping code-correctness proof check."
  echo "Set OPENJML_HOME or install OpenJML 21.0.30 to run it."
  exit 0
fi

if [[ ! -f "$TARGET" ]]; then
  echo "LedgerLaws.java was not found at $TARGET." >&2
  exit 1
fi

echo "Running OpenJML 21.0.30 on $TARGET"
"$OPENJML" -esc -source 21 -target 21 "$TARGET"
echo "OpenJML code-correctness check completed."
