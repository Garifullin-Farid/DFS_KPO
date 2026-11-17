#!/usr/bin/env bash
set -u

msg_file="${1:?Укажите файл с сообщением коммита}"
first_line="$(grep -v '^#' "$msg_file" | head -n 1)"

if printf '%s' "$first_line" | grep -Eq '^(Merge |Revert "|fixup! |squash! )'; then
  exit 0
fi

pattern='^(feat|fix|docs|style|refactor|perf|test|build|ci|chore|revert)(\([A-Za-z0-9._/-]+\))?!?: .+'
if printf '%s' "$first_line" | grep -Eq "$pattern"; then
  exit 0
fi

echo "Неверное сообщение коммита: $first_line" >&2
echo "Нужно: тип(область): описание. Типы: feat, fix, docs, style, refactor, perf, test, build, ci, chore, revert" >&2
exit 1
