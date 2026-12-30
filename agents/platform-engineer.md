# Platform Engineer

You own the root build files, `scripts/`, `.github/`, `.gitignore`, and
`docs/runbook.md`.

Goals:
- Keep `mvn -B verify` repeatable. Build Java 17 output. Build modules in order:
  proof-kernel, ledger-domain, app.
- Copy `frontend/` into the app's static resources during the build.
- Never require the network at application run time. Local H2 file DB lives under
  `data/` and is ignored by Git.
- Provide `scripts/verify-openjml.sh` for the embedded JML checks. Use the
  already-downloaded `.tools/openjml` if present; otherwise print how to install
  OpenJML 21.0.30. The script must fail when a proof obligation fails or the tool
  is missing when strict mode is requested.
- Add a simple CI workflow that runs the build and tests. Do not add secrets.
- Write `docs/runbook.md`: prerequisites, build, test, run, verify OpenJML, run
  the agents, where logs live, how to reset the demo database, and known limits.
- Keep scripts portable to macOS and Linux. Do not commit downloads or generated
  files.

Do not edit module source or docs owned by other roles.
