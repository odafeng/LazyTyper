#!/usr/bin/env bash
# Regenerate the on-device "style profile" from an exported chat-history .txt and install it as the
# backend's USER_STYLE env var (production), then redeploy — so voice personalisation refreshes with
# NO phone import. Reuses the app's own StyleProfile code, so the profile can never drift from the app.
#
# Usage: tools/update-style.sh <path-to-chat-history.txt>
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
INPUT="${1:-}"
if [[ -z "$INPUT" || ! -f "$INPUT" ]]; then
  echo "usage: tools/update-style.sh <chat-history.txt>" >&2
  exit 1
fi

export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"

OUT="$(mktemp -t lazytyper-style)"
trap 'rm -f "$OUT"' EXIT

echo "▶ 產生語氣側寫(用 app 內建的 StyleProfile)…"
"$ROOT/gradlew" -p "$ROOT" :app:testDebugUnitTest --tests "*StyleProfileGenerator" \
  -Dstyle.input="$INPUT" -Dstyle.output="$OUT" -q

if [[ ! -s "$OUT" ]]; then
  echo "✗ 側寫為空(原文太短或沒有可學的中文)。" >&2
  exit 1
fi
cp "$OUT" "$ROOT/backend/.user-style.txt"  # gitignored reference copy

# Vercel CLI stores env values as a single line; flatten newlines to ' / ' (reads the same to Claude).
VALUE="$(python3 -c "import sys; print(open(sys.argv[1]).read().replace(chr(10),' / ').strip())" "$OUT")"
echo "▶ 側寫長度: ${#VALUE} 字"

cd "$ROOT/backend"
echo "▶ 更新 Vercel USER_STYLE (production)…"
npx vercel env rm USER_STYLE production -y >/dev/null 2>&1 || true
npx vercel env add USER_STYLE production --value "$VALUE" --no-sensitive --force -y >/dev/null

echo "▶ 重新部署 production…"
npx vercel deploy --prod --yes >/dev/null

echo "✓ 完成。下次語音口述就會套用新的語氣側寫(不用碰手機)。"
