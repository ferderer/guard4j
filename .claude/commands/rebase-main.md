---
description: Rebase current branch onto origin/main, fold in fixups and push safely
disable-model-invocation: true
allowed-tools: Bash(git status:*), Bash(git branch:*), Bash(git fetch:*), Bash(git rebase:*), Bash(GIT_SEQUENCE_EDITOR=: git rebase:*), Bash(git log:*), Bash(git diff:*), Bash(git add:*), Bash(git push:*), Bash(git rev-parse:*)
---

Current branch: !`git branch --show-current`
Upstream: !`git rev-parse --abbrev-ref --symbolic-full-name @{u} 2>/dev/null || echo "none"`
Working tree: !`git status --short`

Bring the current branch onto `origin/main`, fold in fixup commits and push (CLAUDE.md, section "Git"):

1. Stop immediately and say why if
   - the branch is `main` or no branch is checked out,
   - there are uncommitted changes (do not stash, do not commit),
   - the upstream is anything other than `origin/<current branch>`.
2. `git fetch --prune origin`.
3. `GIT_SEQUENCE_EDITOR=: git rebase -i --autosquash origin/main`
   (interactive without an editor, so `fixup!` commits land on their target).
4. On conflicts:
   - Show them with `git diff`, resolve them so that both intentions survive, `git add`, then
     `git rebase --continue`.
   - If the intention of one side is unclear: `git rebase --abort`, describe the conflict briefly and ask instead of
     guessing.
   - After a resolved conflict and before pushing, run `mvn verify` for the modules the conflict touched. If anything
     is red: do not push, report.
5. Push: without upstream `git push -u --force-with-lease --force-if-includes origin HEAD`, otherwise
   `git push --force-with-lease --force-if-includes`. If Git rejects the push because the remote has something new:
   do not force, report.
6. Finally show `git log --oneline origin/main..HEAD` and whether any `fixup!` commits are left.
