#!/usr/bin/env bash
# Create or remove an isolated worktree for one agent task.
# Usage: scripts/agent-worktree.sh start <role> <task>
#        scripts/agent-worktree.sh clean <role> <task>
set -euo pipefail

action="${1:-}"
role="${2:-}"
task="${3:-}"
if [[ -z "$action" || -z "$role" || -z "$task" ]]; then
  echo "Usage: $0 {start|clean} <role> <task>" >&2
  exit 2
fi
if [[ ! "$role" =~ ^[a-z0-9-]+$ || ! "$task" =~ ^[a-z0-9-]+$ ]]; then
  echo "Role and task must use lowercase letters, digits, and hyphens only." >&2
  exit 2
fi

root="$(git rev-parse --show-toplevel)"
branch="agent/$role/$task"
dir="$root/.worktrees/$role-$task"

case "$action" in
  start)
    if [[ -e "$dir" ]]; then
      echo "Worktree already exists: $dir" >&2
      exit 1
    fi
    if git show-ref --verify --quiet "refs/heads/$branch"; then
      git worktree add "$dir" "$branch"
    else
      git worktree add -b "$branch" "$dir" main
    fi
    echo "Worktree ready: $dir (branch $branch)"
    ;;
  clean)
    git worktree remove "$dir"
    echo "Removed worktree: $dir"
    echo "Branch $branch is kept until the lead deletes it."
    ;;
  *)
    echo "Unknown action: $action" >&2
    exit 2
    ;;
esac
