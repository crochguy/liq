#!/data/data/com.termux/files/usr/bin/bash
# Usage: bash update.sh v1.1.0
set -e
TAG="${1:-v1.1.0}"

git add -A
git commit -m "LIQ $TAG: flash, timer, grid, torch, EV, burst, capture animations" || true
git push origin main
git tag "$TAG"
git push origin "$TAG"

echo
echo "Pushed $TAG. Check the Actions tab; LIQ.apk lands in Releases in ~5-8 minutes."
