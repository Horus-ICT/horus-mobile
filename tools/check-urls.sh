#!/usr/bin/env bash
# Fails when the old owner name (medhatsaif010) shows up anywhere new. The repositories moved to Horus-ICT;
# the old GitHub URLs still redirect, and a few places keep them on purpose (listed below). Run in CI.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
allowed='^(CLAUDE\.md:'\
'|tools/check-urls\.sh:'\
'|\.github/CODEOWNERS:.*@medhatsaif010\b'\
'|\.github/workflows/(backup|rekey)\.yml:.*(--assignee medhatsaif010|github\.actor == .medhatsaif010.)'\
'|\.github/workflows/guard\.yml:[0-9]+: +OWNER: medhatsaif010$'\
'|app/src/(direct|main)/java/com/horusict/shield/(Updater|Intel)\.kt:.*"https://github\.com/medhatsaif010/horus-(mobile-releases|intel)/releases/download/'\
'|app/src/testDirect/java/com/horusict/shield/UpdaterTest\.kt:.*"https://github\.com/medhatsaif010/horus-mobile-releases/releases/download/)'
# the person's GitHub login (issue assignee, rekey's owner check) and the fallback download URLs that let
# phones with an old build keep working through the redirect, and the test that those fallback URLs stay
# accepted by the update checks, are the only intended uses
bad=$(git grep -n -I 'medhatsaif010' -- . ':!*.png' ':!*.jpg' | grep -Ev "$allowed" || true)
if [ -n "$bad" ]; then
  echo "::error::New reference to the old owner medhatsaif010. Use github.com/Horus-ICT/... instead:"
  echo "$bad"
  exit 1
fi
echo "check-urls: no new references to the old owner"
