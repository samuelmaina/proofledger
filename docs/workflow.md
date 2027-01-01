# Team workflow and Git rules

## Branch model

- `main` holds released, verified work only. Nobody pushes unreleased changes or
  commits directly to `main`.
- Each task uses a short branch: `agent/<role>/<task>`, for example
  `agent/frontend-engineer/admin-panel`.
- Each active agent gets its own Git worktree under `.worktrees/<role>-<task>`.
  Worktrees share the object database and never share a working folder.
- Start a branch from current `main` or the active release branch. Rebase your
  own branch before review. Do not rebase a branch that someone else is using.
- Versioned release branches: `release/vX.Y.Z` collect approved local changes
  for one release (for example `release/v0.1.0`). Role branches open pull
  requests into the active release branch. QA and Code Reviewer approve before
  the Delivery Lead merges the pull request with `--no-ff`.
- When the release branch passes checks, the Delivery Lead opens a pull request
  from `release/vX.Y.Z` into `main`. After merge, tag the merge commit
  `vX.Y.Z`. Keep merged release branches for audit; never rewrite shared history.
- Merge only after Code Reviewer and QA approve the change. A merge commit
  records the handoff.

## Concurrent work rules

1. **One writer per path.** The ownership table in `AGENTS.md` is the rule.
2. **Contracts before code.** Shared types and HTTP shapes live in
   `docs/contracts/`. Change a contract only with a written proposal in
   `docs/proposals/`; the architect or lead accepts it before code changes.
3. **Small changes.** One branch does one job. Keep formatting changes separate.
4. **No generated files in Git.** Do not commit `target/`, databases, logs, or
   `.agent-done`.
5. **No drive-by edits.** If you find a bug outside your paths, write it in your
   handoff and open an issue or proposal.
6. **Tests belong to the owner of the behavior.** QA owns acceptance tests under
   `tests/`; module owners keep unit tests next to their code.

## Test-first work

Code follows red, green, refactor: a failing test first, then the smallest fix,
then cleanup with the test green. Non-code work follows the same shape: write the
checklist or falsifiable question first, then produce the artifact and show the
evidence. Each PR description must name the first failing check and the passing
check after the change. See `AGENTS.md` for the strict rule.

## Commit messages

Use `type(scope): why` in the imperative mood. Types: `feat`, `fix`, `test`,
`docs`, `refactor`, `build`, `chore`, `ci`. Keep each commit buildable when
possible. Do not use messages like "changes" or "final".

Every commit body names the AI model that did the work, for example:

```text
AI-Model: DeepSeek V4.1 Flash Efficient
```

If another model does a task, name that model instead. Do not claim that one
model did work from another model.

## Helpers

```bash
# Make a worktree and branch from main
scripts/agent-worktree.sh start proof-engineer proof-kernel

# Check a branch before handoff (run inside the agent worktree)
mvn -B verify

# Remove a clean worktree after its branch is merged
scripts/agent-worktree.sh clean proof-engineer proof-kernel
```

## Handoff format

Put this in `.agent-done` in your worktree and in your pull-request text:

```text
Role:
Branch and commit:
What changed:
Rules added or preserved:
Checks run and result:
Open questions or risks:
```

The Delivery Lead checks the diff, the tests, and the role boundaries before a
merge. QA and Code Reviewer do not approve their own changes.
