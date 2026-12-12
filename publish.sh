#!/data/data/com.termux/files/usr/bin/bash
# Run inside the LIQ folder in Termux:  bash publish.sh
set -e

pkg install -y git gh >/dev/null 2>&1 || true

if ! gh auth status >/dev/null 2>&1; then
  echo "Log in to GitHub (choose GitHub.com > HTTPS > Login with a web browser)"
  gh auth login
fi

git config user.name  >/dev/null 2>&1 || git config --global user.name  "$(gh api user -q .login)"
git config user.email >/dev/null 2>&1 || git config --global user.email "$(gh api user -q .login)@users.noreply.github.com"

[ -d .git ] || git init -b main
git add -A
git commit -m "LIQ camera app" || true

gh repo create liq --public --source=. --remote=origin --push

git tag v1.0.0
git push origin v1.0.0

echo
echo "Done. GitHub Actions is building the APK now:"
gh repo view --web >/dev/null 2>&1 || true
echo "  Actions tab  -> build progress"
echo "  Releases tab -> LIQ.apk appears in ~5-8 minutes"
