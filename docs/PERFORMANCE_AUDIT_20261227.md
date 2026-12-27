# RFTV catalogue CPU audit — 2026-12-27

Baseline: verified stable `9461af50658906f0574bf03329f45524a598234a` (0.9.68). The catalogue itself, device identities, package trust, dependency/role/UID gates and authorization policy are unchanged.

## Findings and change

`ExactCatalogueProfilePolicy.androidMatches` previously compiled two regular expressions and constructed a set on each invocation. `matches` also parsed an Android label on unrelated manufacturer/model entries. Compile the same expressions once, require every recognized SDK value to equal the target and at least one recognized value, preserve the ambiguous-label veto, and reject unrelated identities before version parsing. Both exact identity and SDK checks remain mandatory; variant veto and exact/automatic criteria are intact.

## Local evidence (JVM, actual bundled catalogue)

- 566 loaded profiles, 74 distinct raw Android labels. Every actual label plus 18 adversarial examples across SDK 23–37: **8,760** baseline/new comparisons identical. Identical label semantics include unsupported, malformed, repeated, ambiguous and mixed-version cases.
- 87,600 label checks per timed iteration, four warmup pairs, five alternating timed pairs on the same cloud JVM: median baseline **84.91 ms**, changed **19.91 ms** (~4.26× faster on this microbenchmark).
- Across 554 identified source profiles, replay all automatic sets and **12,074** installed-list held-out manual assessments (each excludes its own profile, with standalone preload flag set for source-stage evaluation). Complete serialized results SHA-256 `55bc4d0397c212570671a00741e92d2e87d5471b45c7a4efef8342bd2b6d2446` identical before/after; 492 total exact source IDs. Three warmed iterations with digest serialization: medians 1859.97 ms and 1738.18 ms (~6.5% lower for this workload; timing varies). This does **not** simulate local package capability checks or real switches.
- Exact-only 554-profile sweep: identical SHA-256 `11a5982bb444a2214dc74cab449209385db82082b1e228700ad5ca87d3e1044a`, five warmed medians 37.58 ms and 9.19 ms. The synthetic sweep is a many-device test; a real scan runs for just one device.
- Six focused JUnit tests, actual catalogue identity regression 3,898 cases (24 positive reports, 22 product and 3 prefix reports) passed using the current source behavior/asset and optimized policy on a JVM. External instrumentation/CI required before merge. Physical TV frame timing, PM calls and scan latency remain unmeasured.

## Next physical acceptance

Compare cold/warm manual inventory, first visible row and full list readiness, remote scroll with app icons and unchanged switch membership. Compare RAM tile response with and without previously authorized ADB and across 50/75/100/125% appearance scales. Only device measurements justify a device-speed claim. No package is disabled by this audit.
