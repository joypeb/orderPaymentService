#!/usr/bin/env bash
set -euo pipefail

usage() {
  cat >&2 <<EOF
사용법:
  $0 <SPEC-NNN|fix> <slug> [base-branch]
  $0 --init-env <SPEC-NNN|fix>
EOF
  exit 2
}

port_in_use() {
  local p=$1 wt
  while IFS= read -r wt; do
    if [[ -f "$wt/.env.worktree" ]] && grep -Fqx "WORKTREE_PORT=$p" "$wt/.env.worktree"; then
      return 0
    fi
  done < <(git worktree list --porcelain | awk '/^worktree /{print substr($0, 10)}')
  return 1
}

resolve_target() {
  local target=$1
  if [[ $target == fix ]]; then
    # SPEC 포트와 분리하고, 워크트리 삭제로 개수가 줄어도 사용 중인 포트를 피한다.
    port=$((4000 + $(git worktree list --porcelain | grep -c '^worktree ')))
    while port_in_use "$port"; do
      ((port += 1))
    done
    id="fix_$port"
  elif [[ $target =~ ^SPEC-([0-9]{3})$ ]]; then
    id=${BASH_REMATCH[1]}
    port=$((3000 + 10#$id))
  else
    usage
  fi
}

init_env() {
  local src_root=$1 target=$2 branch=$3 port=$4 id=$5 file
  if [[ -e $target/.env.worktree || -L $target/.env.worktree ]]; then
    echo "기존 .env.worktree를 덮어쓸 수 없습니다." >&2
    exit 1
  fi
  umask 077
  set -C
  printf 'WORKTREE_PORT=%s\nTEST_DB_SCHEMA=wt_%s\n' "$port" "$id" > "$target/.env.worktree"
  for file in .env .env.local; do
    [[ -f $src_root/$file && ! -L $src_root/$file ]] || continue
    if [[ -e $target/$file || -L $target/$file ]]; then
      echo "기존 $file 파일을 유지합니다." >&2
      continue
    fi
    cat "$src_root/$file" > "$target/$file"
  done
  printf '워크트리: %s (%s)\n.env.worktree 설정을 적용하세요. WORKTREE_PORT=%s TEST_DB_SCHEMA=wt_%s\n' \
    "$target" "$branch" "$port" "$id"
}

if [[ ${1:-} == --init-env ]]; then
  [[ $# -eq 2 ]] || usage
  root=$(git rev-parse --show-toplevel)
  main_root=$(git worktree list --porcelain | awk '/^worktree /{print substr($0, 10); exit}')
  if [[ $root == "$main_root" ]]; then
    echo "--init-env는 main이 아닌 워커 워크트리 내부에서 실행하세요." >&2
    exit 1
  fi
  resolve_target "$2"
  branch=$(git branch --show-current)
  init_env "$main_root" "$root" "${branch:-HEAD}" "$port" "$id"
  exit 0
fi

[[ $# -eq 2 || $# -eq 3 ]] || usage
slug=$2
base=${3:-main}
[[ $slug =~ ^[a-zA-Z0-9][a-zA-Z0-9_-]*$ && $base != -* ]] || usage
root=$(git rev-parse --show-toplevel)
cd "$root"
resolve_target "$1"

if [[ $1 == fix ]]; then
  branch="fix/$slug"
  path="${root}-wt/fix-$slug"
else
  branch="spec/$id-$slug"
  path="${root}-wt/$id-$slug"
  if [[ -n $(git branch --list "spec/$id-*") ]]; then
    echo "$1 브랜치가 이미 있습니다. git worktree list로 확인하세요." >&2
    exit 1
  fi
fi

if [[ -e $path || -L $path ]] || git cat-file -e "$base:.env.worktree" 2>/dev/null; then
  echo "기존 워크트리 경로나 .env.worktree를 덮어쓸 수 없습니다." >&2
  exit 1
fi
git worktree add -b "$branch" -- "$path" "$base"
init_env "$root" "$path" "$branch" "$port" "$id"
