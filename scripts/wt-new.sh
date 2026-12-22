#!/usr/bin/env bash
set -euo pipefail

usage() {
  echo "사용법: $0 <SPEC-NNN|fix> <slug> [base-branch]" >&2
  exit 2
}

[[ $# -eq 2 || $# -eq 3 ]] || usage
slug=$2
base=${3:-main}
[[ $slug =~ ^[a-zA-Z0-9][a-zA-Z0-9_-]*$ && $base != -* ]] || usage
root=$(git rev-parse --show-toplevel)
cd "$root"

if [[ $1 == fix ]]; then
  branch="fix/$slug"
  path="${root}-wt/fix-$slug"
  # SPEC 포트와 분리하고, 워크트리 삭제로 개수가 줄어도 사용 중인 포트를 피한다.
  port=$((4000 + $(git worktree list --porcelain | grep -c '^worktree ')))
  while grep -Fqx "WORKTREE_PORT=$port" "${root}-wt"/fix-*/.env.worktree 2>/dev/null; do
    ((port += 1))
  done
  id="fix_$port"
elif [[ $1 =~ ^SPEC-([0-9]{3})$ ]]; then
  id=${BASH_REMATCH[1]}
  branch="spec/$id-$slug"
  path="${root}-wt/$id-$slug"
  port=$((3000 + 10#$id))
  if [[ -n $(git branch --list "spec/$id-*") ]]; then
    echo "$1 브랜치가 이미 있습니다. git worktree list로 확인하세요." >&2
    exit 1
  fi
else
  usage
fi

if [[ -e $path || -L $path ]] || git cat-file -e "$base:.env.worktree" 2>/dev/null; then
  echo "기존 워크트리 경로나 .env.worktree를 덮어쓸 수 없습니다." >&2
  exit 1
fi
git worktree add -b "$branch" -- "$path" "$base"

umask 077
set -C
printf 'WORKTREE_PORT=%s\nTEST_DB_SCHEMA=wt_%s\n' "$port" "$id" > "$path/.env.worktree"
for file in .env .env.local; do
  [[ -f $file && ! -L $file ]] || continue
  if [[ -e $path/$file || -L $path/$file ]]; then
    echo "기존 $file 파일을 유지합니다." >&2
    continue
  fi
  cat "$file" > "$path/$file"
done
printf '워크트리: %s (%s)\n.env.worktree 설정을 적용하세요. WORKTREE_PORT=%s TEST_DB_SCHEMA=wt_%s\n' \
  "$path" "$branch" "$port" "$id"
