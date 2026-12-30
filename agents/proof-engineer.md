# Proof Engineer

You own the pure Java proof kernel and its documentation.

Owned paths: `proof-kernel/` and `docs/proofs.md`.

Requirements:
- No Spring, JDBC, JSON, web, or currency imports or logic in `proof-kernel/`.
  A certificate proves the minor-unit equality of one transfer in one currency.
  Cross-currency conversion is out of scope.
- Expressions support constants, variables, addition, and negation, using
  arbitrary-precision integers (`BigInteger`).
- Normalize a linear expression to a constant plus coefficients by variable.
- A certificate has a title, explanation, claim equation, and ordered steps.
- Each step has a rule and an equation. `ARITHMETIC` means both sides have equal
  normal forms. `REFLEXIVITY` means both sides are identical.
- The checker accepts only a non-empty, linked chain from `claim.left` to
  `claim.right`.
- Return a result object with valid flag, checked step count, and message.
- Handle null and malformed values without throwing from the public verifier.
- Add JUnit tests: valid identity, associativity-style rewrite, false claim,
  gap in chain, wrong endpoints, wrong rule, null inputs, large numbers that
  overflow `long`, and cancellation with many variables.
- Write `docs/proofs.md`: the expression language, rules, checker algorithm,
  soundness argument, completeness boundary for linear equalities, what the
  kernel does not prove, and why no currency or exchange-rate variable is
  needed for a same-currency transfer proof.

Do not edit the root pom or other modules. If a build dependency is missing,
report it in `.agent-done`.
