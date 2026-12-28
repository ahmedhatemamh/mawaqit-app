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
    # One line per PR of this branch, from every page; the name is sent as a value, so "#" or "&" in it cannot cut the URL.
    prs=$(gh api --method GET --paginate "repos/$full/pulls" -f state=all -f "head=ahmedhatemamh:$name" -f per_page=100 \
      --jq '.[] | (if .state == "open" then "open" elif .merged_at != null then "merged" else "closed" end) + " " + .head.sha + " امسح PR #\(.number): \(.html_url)"')
    line=""
    if ! grep -q '^open ' <<<"$prs"; then
      line=$(awk -v sha="$sha" '$1 == "merged" && $2 == sha { sub(/^[^ ]+ [^ ]+ /, ""); print; exit }' <<<"$prs")
    fi
    if [ -n "$line" ]; then
      printf '%s  (%s %s)\n' "$line" "$repo" "$name"
      found=1
    fi
  done <<<"$branches"
done
[ "$found" = 1 ] || echo "no branches to delete"
