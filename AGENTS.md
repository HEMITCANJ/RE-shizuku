# Repository workflow notes

## Versioning

- Every project modification must increment `versionCode` by exactly 1 from its current value.
- Change `versionName` only when the user explicitly supplies a new value; otherwise preserve it.
- Keep the root, manager, and shell version declarations synchronized.
- Do not infer a new `versionName` from `versionCode` or a release convention.
