# Kotlin/native engine contract

The prototype boundary is deliberately small. UI, history, settings storage and expression editing remain outside the native library.

## Contract

- Input is one expression string plus an immutable evaluation-options snapshot.
- Output is a typed success or failure; native exceptions must never cross JNI.
- The adapter owns one native calculator instance initially.
- All calls are serialized on a dedicated executor until upstream thread-safety is verified.
- Input size and evaluation resource limits must be enforced.
- Parsing and printing options are explicit. Keep source text, normalized expression, engine result and display text distinct.
- The existing KalC engine remains authoritative in production until parity tests pass.

## Result semantics

A successful result preserves engine output and structured metadata where available. Errors distinguish invalid syntax, unsupported operation, domain/range error, resource limit and native/internal failure.

Do not silently retry a failed Qalculate expression with the legacy engine: differing semantics could produce a plausible but incorrect answer.

## Candidate regression vectors

Confirm syntax and expected results against the pinned Qalculate release before treating these as tests:

- `123456789 * 987654321`
- `1 / 7`
- `10^500`
- `(1+2i)*(3-4i)`
- `d/dx(sin(x^2))`
- Definite integral of x squared from 0 to 3
- `5 m/s` converted to `km/h`
- Determinant of `[[1,2],[3,4]]`

Every vector needs an explicit precision and formatting policy.
