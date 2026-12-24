#!/usr/bin/env bash
set -eu

mode=worker
if [[ ${1:-} == --pre-merge ]]; then
  mode=pre-merge
  shift
fi
if [[ $# != 1 || ! $1 =~ ^SPEC-[0-9]{3}$ ]]; then
  echo "사용법: $0 [--pre-merge] <SPEC-NNN>" >&2
  exit 1
fi
root=$(git rev-parse --show-toplevel) || exit 1
cd "$root"
exec python3 - "$1" "$mode" <<'PY'
import os
import re
import shlex
import shutil
import subprocess
import sys
from fnmatch import fnmatchcase
from pathlib import Path

spec_id, mode = sys.argv[1:]
number = spec_id[-3:]


def fail(message):
    sys.exit(f"[FAIL] {message}")


def read_paths(document):
    # shortcut: 두 경로 키의 블록 목록과 한 줄 배열만 지원한다. YAML 앵커 등이 필요하면 전용 파서로 전환한다.
    lines = document.splitlines()
    if not lines or lines[0] != "---" or "---" not in lines[1:]:
        fail("spec.md YAML frontmatter 누락")
    fields = {}
    in_sdd = False
    indent = key = None
    for line in lines[1:lines.index("---", 1)]:
        text = line.lstrip()
        if not text or text.startswith("#"):
            continue
        level = len(line) - len(text)
        if level == 0:
            in_sdd = bool(re.fullmatch(r"x-sdd:\s*(?:#.*)?", line))
            key = indent = None
            continue
        if not in_sdd:
            continue
        if indent is None:
            indent = level
        if level == indent and not text.startswith("- "):
            key, _, value = text.partition(":")
            if key not in ("owns", "shared_files_blocked"):
                key = None
                continue
            if key in fields:
                fail(f"x-sdd.{key} 중복")
            fields[key] = []
            value = value.strip()
            if not value or value.startswith("#"):
                continue
            match = re.fullmatch(r"\[(.*?)\]\s*(?:#.*)?", value)
            if not match:
                fail(f"x-sdd.{key} 목록 형식 오류")
            lexer = shlex.shlex(match[1], posix=True)
            lexer.whitespace = ","
            lexer.whitespace_split = True
            lexer.commenters = ""
            fields[key] = [s.strip() for s in lexer]
            key = None
        elif key:
            if not text.startswith("- "):
                fail(f"x-sdd.{key} 목록 형식 오류")
            value = text[2:].strip()
            if value.startswith(("'", '"')):
                path, = shlex.split(value, comments=True)
            else:
                path = re.split(r"\s+#", value, maxsplit=1)[0]
                if path.startswith("#"):
                    fail(f"x-sdd.{key} 빈 경로")
            fields[key].append(path)
    for name in ("owns", "shared_files_blocked"):
        if name not in fields or not all(fields[name]):
            fail(f"x-sdd.{name} 누락 또는 빈 경로 (항목이 없으면 [] 사용)")
    return fields["owns"], fields["shared_files_blocked"]


# '*'는 한 경로 요소만, '**'는 디렉터리 경계를 넘어 일치한다.
def matches(parts, pattern):
    if not pattern:
        return not parts
    if pattern[0] == "**":
        return any(matches(parts[i:], pattern[1:]) for i in range(len(parts) + 1))
    return bool(parts) and fnmatchcase(parts[0], pattern[0]) and matches(parts[1:], pattern[1:])


def git_paths(*args, prefix=0):
    raw = subprocess.check_output(["git", *args, "--no-renames", "-z", "--"])
    return {os.fsdecode(item[prefix:]) for item in raw.split(b"\0") if item}


specs = list(Path("specs").glob(f"{number}_*/spec.md"))
if len(specs) != 1 or specs[0].is_symlink() or specs[0].parent.is_symlink():
    fail(f"{spec_id}의 고유한 spec.md를 찾을 수 없음")
spec = specs[0]
folder = spec.parent.as_posix()
slug = spec.parent.name[4:]
meta = {f"{folder}/plan.md", f"{folder}/change-request.md"}
if mode == "pre-merge":
    meta.update({f"{folder}/review.md", f"reports/{spec_id}_{slug}.md"})

try:
    # 이름 변경은 원본 삭제와 신규 추가로 나누어 양쪽 경로를 검사한다.
    changed = git_paths("diff", "--name-only", "main...HEAD")
    changed |= git_paths("status", "--porcelain=v1", "--untracked-files=all", prefix=3)
    document = spec.read_text(encoding="utf-8")
    owns, blocked = read_paths(document)
except (OSError, ValueError, subprocess.CalledProcessError) as error:
    fail(f"변경 파일 또는 명세 조회 오류: {error}")

for path in sorted(changed):
    parts = path.split("/")
    always_blocked = (
        path == "log.md"
        or parts[0] in (".sdd", "domain", "contracts")
        or any(matches(parts, p.split("/")) for p in blocked)
    )
    worker_blocked = mode == "worker" and (
        parts[0] == "reports" or parts[-1] == "review.md"
    )
    if always_blocked or worker_blocked:
        fail(f"차단 경로: {path!r}")
    if path in meta or matches(parts, ["history", "????-??-??", f"*_{spec_id}_*.md"]):
        continue
    if parts[0] in ("specs", "reports", "history") or not any(matches(parts, p.split("/")) for p in owns):
        fail(f"소유권 밖 경로: {path!r}")

results = [("PASS", f"{spec_id} 소유권 ({mode}, {len(changed)}개 파일)")]
marker = rf"{spec_id}-AC[0-9]+"
required = set(re.findall(marker, document))
if required:
    if not shutil.which("rg"):
        fail("AC 검사에 필요한 rg 미설치")
    found = subprocess.run(["rg", "--no-config", "--no-filename", "-o", "-g",
                            "*.{java,kt,js,jsx,ts,tsx,mjs,cjs,mts,cts}", marker, "."],
                           stdout=subprocess.PIPE, text=True)
    if found.returncode not in (0, 1):
        fail("rg AC 검색 오류")
    missing = required - set(found.stdout.splitlines())
    results.append(("FAIL", "AC 누락: " + ", ".join(sorted(missing))) if missing else ("PASS", "AC 마커"))
else:
    results.append(("SKIP", "명세에 AC 마커 없음"))


def check(directory, *command):
    label = f"{directory} · {' '.join(command)}"
    try:
        code = subprocess.run(command, cwd=directory).returncode
        results.append(("PASS" if code == 0 else "FAIL", label))
    except OSError as error:
        results.append(("FAIL", f"{label} ({error})"))


backend = "backend" if Path("backend/gradlew").is_file() else "."
frontend = "frontend" if Path("frontend/package.json").is_file() else "."
for task in ("test", "check", "compileJava"):
    check(backend, "./gradlew", task)
if Path(frontend, "package.json").is_file():
    for task in ("test", "lint", "typecheck"):
        check(frontend, "pnpm", task)
else:
    results.append(("SKIP", "프론트엔드 package.json 없음 (pnpm test, lint, typecheck 생략)"))

apis = sorted(str(path) for path in Path("contracts/api").glob("*.openapi.yaml"))
linter = shutil.which("redocly") or shutil.which("spectral")
if not apis:
    results.append(("SKIP", "OpenAPI 계약 없음"))
elif not linter:
    results.append(("SKIP", "Redocly와 Spectral 미설치"))
else:
    check(".", linter, "lint", *apis)

for state, label in results:
    print(f"[{state}] {label}")
sys.exit(1 if any(state == "FAIL" for state, _ in results) else 0)
PY
