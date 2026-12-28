#!/usr/bin/env bash
# Lists the branches Ahmed still has to delete: branches that exist on GitHub now
# and whose tip is exactly the head of a merged PR (so nothing unmerged is lost).
# Run it before writing any delete request; a branch that is not listed is never asked for.
set -euo pipefail

found=0
for repo in mawaqit-app mawaqit-data; do
  full="ahmedhatemamh/$repo"
  branches=$(gh api --paginate "repos/$full/branches?per_page=100" --jq '.[] | select(.name != "main") | .name + " " + .commit.sha')
  while read -r name sha; do
    [ -n "$name" ] || continue
    line=$(gh api "repos/$full/pulls?state=all&head=ahmedhatemamh:$name&per_page=100" \
      --jq "if any(.[]; .state == \"open\") then empty else ([.[] | select(.merged_at != null and .head.sha == \"$sha\")][0] // empty | \"امسح PR #\(.number): \(.html_url)\") end")
    if [ -n "$line" ]; then
      printf '%s  (%s %s)\n' "$line" "$repo" "$name"
      found=1
    fi
  done <<<"$branches"
done
[ "$found" = 1 ] || echo "no branches to delete"
