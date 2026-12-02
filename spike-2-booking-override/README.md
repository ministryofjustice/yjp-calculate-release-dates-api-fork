# Spike 2: ADR-001 option b) — shared `BookingAssembler`

| | |
|---|---|
| Status | Throwaway spike. Nothing committed, pushed or opened as a PR. |
| Date | 2 December 2026 |
| Base commit | `3e7413ed` (CRDS fork `main`) |
| YJP API used for parity | `yjb-platform` at `0da4ad1`, built into a scratch folder (nothing written to `yjb-platform`) |
| Worktree (kept) | `/Users/kate.staneva/Sites/yjp-calculate-release-dates-api-fork/.claude/worktrees/agent-a48ba68bb4e461db3` |

Paths starting `…/` are under `src/main/kotlin/uk/gov/justice/digital/hmpps/calculatereleasedatesapi/`.

## 1. Purpose

Implement ADR-001 option b) end to end (design proposal §5) and prove three things:

1. **Existing CRDS (NOMIS) behaviour is unchanged.** Full suite before and after: the same 2735 tests pass, with the same names and outcomes (§5).
2. **The youth route works.** `POST /youth/dto/calculations` builds its own `Booking` through the shared `BookingAssembler`, runs the existing engine and returns YJP-shaped dates. It matches the YJP API in 7 of 9 cases; the other 2 differ only in the known mismatches M1 and M2 (§6).
3. **Youth code is separate from CRDS code.** A guard test scans files and compiled classes (§7).

## 2. Files

Only the files created or modified are in this folder, at their repo-relative paths.

| File | Kind | What |
|---|---|---|
| `…/service/BookingAssembler.kt` | **NEW-CRDS-SHARED** (green) | `DtoSentenceInput`; `object BookingAssembler` (`sentenceId`, `dtoSentence`, `deductionFor`); top-level `isPrePcscDtoWithDeductions` |
| `…/service/TransformFunctions.kt` | **MODIFIED-CRDS** (green) | DTO branch calls `BookingAssembler.dtoSentence` with key `"${bookingId}-${sequence}"` (line 181); adjustment building calls `BookingAssembler.deductionFor` (line 326); now-unused `model.Adjustment` import removed. NOMIS lookup by bookingId/sentenceSequence, the recall/UAL type mapping and the booking-level `fromDate` fallback stay in this file |
| `…/validation/validator/PrePcscDtoAdjustmentValidator.kt` | **MODIFIED-CRDS** (green) | Still implements `PreCalculationSourceDataValidator`; its condition calls `isPrePcscDtoWithDeductions` (line 24) |
| `…/youth/controller/YouthDtoCalculationController.kt` | **NEW-YOUTH** (purple) | `POST /youth/dto/calculations`, `@PreAuthorize("hasRole('CALCULATE_RELEASE_DATES__YOUTH_DTO__RW')")` (placeholder role), controller-local `@ExceptionHandler`s → `400 {errors}` |
| `…/youth/model/YouthDtoCalculationRequest.kt` | NEW-YOUTH | YJP request superset + `dateOfBirth` + `consecutiveToIndex` |
| `…/youth/model/YouthDtoCalculationResponse.kt` | NEW-YOUTH | YJP-shaped response (dates and statuses only) + `{errors}` body |
| `…/youth/service/YouthDtoRequestValidator.kt` | NEW-YOUTH | Plain `@Component`; does **not** implement any CRDS `Validator`. 4–24 months, consecutive only to earlier terms, remand before sentence date, tagged bail ≥ 0, required fields, and the shared pre-PCSC rule |
| `…/youth/service/YouthEngineInputMapper.kt` | NEW-YOUTH | Form → `DtoSentenceInput` (keys `term-0`, `term-1`, …) / `deductionFor` → `Booking`. Offender reference is a random UUID, never the name |
| `…/youth/service/YouthDtoCalculationService.kt` | NEW-YOUTH | validate → map → `CalculationService.calculateReleaseDates(booking, CalculationUserInputs(), false)` → translate. Saves nothing |
| `…/youth/service/YouthResultTranslator.kt` | NEW-YOUTH | SED→`sled`, unadjusted + final MTD, ETD/LTD with a status from the engine's own length-band checks (`durationIsGreaterThanOrEqualTo`), ERD = ETD if `erdEligible`, otherwise `not_eligible`. `TODO(youth)` for full YJP wording |
| `src/test/…/service/BookingAssemblerTest.kt` | NEW-CRDS-SHARED test (green) | UUID parity with `generateUUIDForSentence`, consecutive link, `deductionFor`, NOMIS transform output equal to the pre-change construction, NOMIS adjustments (sentence-linked, booking-level fallback, UAL info, missing-sentence filter), pre-PCSC rule |
| `src/test/…/youth/YouthIsolationTest.kt` | NEW-YOUTH test | Isolation guard (§7) |
| `src/test/…/youth/YouthDtoParityTest.kt` | NEW-YOUTH test | Parity with the YJP API fixtures; M1/M2 asserted as expected differences |
| `src/test/…/youth/YouthDtoCalculationControllerIntTest.kt` | NEW-YOUTH test | 401/403/200, consecutive 6 + 4 months, 400 errors, shared pre-PCSC rule, malformed JSON, no youth `Validator` beans |
| `src/test/resources/test_data/youth/case-A.json` … `case-I.json` | NEW-YOUTH fixtures | Request + YJP API response, captured 2 December 2026 |
| `changes-to-crds.patch` | — | `git diff` of the 2 modified existing CRDS files only |

No other existing file was touched: `git status` in the worktree shows exactly the 2 modified files above, plus new files.

## 3. How to apply

From the root of a clean CRDS checkout at `3e7413ed`:

```bash
SPIKE=docs/claude-output-local/architecture-proposal/spike-2-booking-override
PKG=src/main/kotlin/uk/gov/justice/digital/hmpps/calculatereleasedatesapi
git apply "$SPIKE/changes-to-crds.patch"                 # the 2 modified CRDS files
cp "$SPIKE/$PKG/service/BookingAssembler.kt" "$PKG/service/"
rsync -a "$SPIKE/$PKG/youth" "$PKG/"
rsync -a "$SPIKE/src/test/" src/test/
./gradlew ktlintCheck test
```

Copying the whole `src/` folder over also works: it holds the full modified versions of the 2 CRDS files.

## 4. Commands run

| # | Command | Result |
|---|---|---|
| 1 | `./gradlew test --continue` on the clean worktree (first attempt) | 2561 tests, 32 failed. **All 32 were environment failures**: every integration-test class failed to start because `localstack/localstack:3` couldn't be pulled (Docker Hub returned `503 Service Unavailable`). Not used as the baseline. |
| 2 | `docker pull localstack/localstack:3` (41 attempts over ~20 min) | Failed every time (503) |
| 3 | `docker pull public.ecr.aws/localstack/localstack:3`, then `docker tag … localstack/localstack:3`. Also `docker pull postgres:18` | OK. `docker buildx imagetools inspect` shows the **same digest** on both registries: `sha256:b279c01f4cfb…f93687c7` |
| 4 | **BEFORE:** changes copied to scratch, tree restored to `HEAD` (`git status` clean), `./gradlew clean test --continue` | **BUILD SUCCESSFUL. 2735 tests: 2735 passed, 0 failed, 0 skipped** (139 result files) |
| 5 | Changes restored; `./gradlew test --tests '*youth*' --tests '*BookingAssemblerTest'` | First run: 6 youth HTTP tests failed — WebTestClient decodes with Jackson 3 and can't build a Jackson 2 `JsonNode`. Fixed in the tests (read the body as text, parse with `objectMapper`). Rerun: 12/12 youth tests passed |
| 6 | Isolation mutation check: planted a CRDS file importing a youth class and a youth class implementing `Validator`; ran `YouthIsolationTest`; deleted both | All 3 guard tests **failed as intended**, naming the planted file/class. Planted files removed |
| 7 | `./gradlew clean ktlintCheck` | **BUILD SUCCESSFUL** (exit 0) |
| 8 | **AFTER:** `./gradlew test --continue` | **BUILD SUCCESSFUL. 2760 tests: 2760 passed, 0 failed, 0 skipped** (143 result files) |
| 9 | Per-test comparison of BEFORE vs AFTER JUnit XML (names normalised to drop JVM lambda hash codes) | Every one of the 2735 BEFORE tests appears in AFTER with the same name and outcome (PASSED). The only additions are the 25 new tests (13 `BookingAssemblerTest`, 8 `YouthDtoCalculationControllerIntTest`, 1 `YouthDtoParityTest`, 3 `YouthIsolationTest`) |

There's a single Gradle `test` task; integration tests (`IntegrationTestBase`: Postgres + LocalStack via Testcontainers) run inside it, so the counts include them.

## 5. NOMIS behaviour: before / after

| | BEFORE (clean `HEAD`) | AFTER (spike applied) |
|---|---|---|
| Tests | 2735 | 2760 (2735 + 25 new) |
| Passed | 2735 | 2760 |
| Failed / errors / skipped | 0 / 0 / 0 | 0 / 0 / 0 |
| Existing tests whose outcome changed | — | **none** |

Direct proofs in `BookingAssemblerTest`:
- `transform()` on a NOMIS DTO (1 year 2 months 3 weeks 4 days, consecutive to sequence 1) **equals** a `DetentionAndTrainingOrderSentence` built field by field the way the old code built it, including `identifier = generateUUIDForSentence(bookingId, 2)` and `consecutiveSentenceUUIDs = [generateUUIDForSentence(bookingId, 1)]`.
- `sentenceId("$bookingId-$sequence") == generateUUIDForSentence(bookingId, sequence)` for 4 pairs, including bookingId `-1`.
- NOMIS adjustments: sentence-linked remand and tagged bail get the sentence date; booking-level UAL falls back to its `fromDate` and keeps `UALAdjustmentAdditionalInfo(ESCAPE)`; an adjustment linked to a missing sentence is still dropped.

## 6. Parity with the YJP API

Expected values: `src/test/resources/test_data/youth/case-*.json`, captured by POSTing each case to a local build of `yjb-platform/apps/api` (`esbuild server.ts --bundle` into the scratch folder, with `@yjb-platform/shared-types` aliased to its TypeScript source so a stale `dist/` couldn't be used). The youth endpoint gets `dateOfBirth` = 2011-01-01 added. 14 fields compared per case. The YJP API's `0` for an uncalculated transfer date is compared as `null`.

| Case | Input | Fields matching | Differences |
|---|---|---|---|
| A | 11 m from 2026-06-29, remand from 2026-06-14 (15 d), tagged bail 3, ERD eligible | 14/14 | — (SLED 2027-05-10, MTD 2026-11-24, ETD 2026-10-24, LTD 2026-12-24) |
| B | 20 m from 2026-03-10, remand 18 d, tagged bail 5 | 14/14 | — |
| C | 6 m from 2026-07-01, remand 10 d | 14/14 | — |
| D | A, not ERD eligible | 14/14 | — (ERD `not_eligible`) |
| E | 12 m from 2026-01-15, no adjustments | 14/14 | — |
| F | 4 m from 2026-05-01, remand 62 d (= custodial period) | 14/14 | — (SLED 2026-06-30, MTD 2026-05-01) |
| G | 4 m from 2026-05-01, remand 151 d (longer than the sentence) | 13/14 | **M2 (expected):** `effectiveDates.sled` YJP **2026-05-01**, CRDS **2026-06-30**. MTD matches (2026-05-01) |
| H | 24 m from 2026-02-01, remand 30 d, tagged bail 10 | 14/14 | — |
| I | exactly 18 m from 2026-04-01 | 8/14 | **M1 (expected):** ETD YJP 2026-11-30 / CRDS 2026-10-30; LTD YJP 2027-01-30 / CRDS 2027-02-28; status YJP `1_month` / CRDS `2_months`; ERD follows ETD |

`YouthDtoParityTest` fails if any untagged difference appears, **and** if a tagged mismatch starts matching. The full field-by-field table is printed by the test and written to `build/youth-parity/parity-results.md`.

**Consecutive case (engine only, no YJP equivalent):** 6 months then 4 months consecutive, both from 2026-06-29, no adjustments → one combined term of 304 days (152 to MTD), SLED 2027-04-28, MTD 2026-11-27, ETD 2026-10-27 / LTD 2026-12-27 (`1_month`), ERD 2026-10-27. Asserted in `YouthDtoCalculationControllerIntTest`.

**Security:** 401 with no token, 403 with `ROLE_RELEASE_DATES_CALCULATOR`, 200 with `ROLE_CALCULATE_RELEASE_DATES__YOUTH_DTO__RW`. All pass.

## 7. Isolation

| Check | How | Result |
|---|---|---|
| No file under `src/main` outside `youth/` references the youth package | `YouthIsolationTest` scans every `.kt` file for `…calculatereleasedatesapi.youth.` | Pass. Fails on a planted file (mutation check) |
| No youth source imports or extends a CRDS `Validator` interface | `YouthIsolationTest` scans `youth/**/*.kt` for `validation.validator.` imports and `: …Validator` supertypes | Pass. Fails on a planted class |
| No compiled youth class is assignable to `Validator`, or annotated `@RestControllerAdvice`/`@ControllerAdvice` | `YouthIsolationTest` loads every `.class` under `youth/` from the main output dir | Pass. Fails on a planted class |
| No youth bean in the `List<Validator>` that `ValidationService` injects | `YouthDtoCalculationControllerIntTest` autowires `List<Validator>` from the real context | Pass |
| Youth errors don't go through the global `ControllerAdvice` | Controller-local handlers; malformed JSON and missing fields return `400 {errors}` | Pass |

Dependencies point one way only: youth → CRDS (`BookingAssembler`, `isPrePcscDtoWithDeductions`, `CalculationService`, engine model classes).

## 8. What I couldn't do, or did differently

- **Docker Hub was failing for `localstack/localstack:3`.** I used the identical-digest image from `public.ecr.aws` and tagged it locally. Nothing in the repo changed for this.
- **Full YJP wording is out of scope** (`TODO(youth)` in the translator and response model): `dayOfWeek`, messages, SLED/MTD statuses (`applied`, `collapsed`, `collapsed-unused`), `effectiveDatesPastAdjustments`, `unusedAdjustmentDays`, `TUSED`. So the response isn't yet byte-compatible with the YJP API.
- **Response shape differences** that remain for now: transfer dates are `null` (the YJP API sends `0`); `calculatedTerms` has one entry per *engine* sentence (a consecutive chain is one entry) and carries `sentencedAt` instead of YJP's `inputSentence`.
- **The youth endpoint rejects 3 and 25 months**, which the YJP API itself accepts (M3). This follows the brief (4–24) and the YJP front end; it's a decision for §6 of the proposal.
- **Booking-level CRDS validators (`PostCalculationValidator`, `PreCalculationBookingValidator`) aren't run** by the youth service. ADR-001 §5.2 suggests running the DTO-relevant ones; that wasn't in this brief.
- **The OpenAPI diff** (proposal §7.4) wasn't checked. The existing `OpenAPIIntTest` passes.

## 9. Self-review (code-review-checklist)

**Verdict:** approve with comments (as a spike).

| # | Severity | Category | Location | Finding | Suggested fix |
|---|---|---|---|---|---|
| 1 | medium | bug | `…/youth/service/YouthDtoCalculationService.kt:24`, `…/youth/service/YouthResultTranslator.kt:54-55` | An exception from the engine (or from the translator's `requireNotNull`s) isn't caught by the controller-local handlers, so it falls through to the global `ControllerAdvice` as a CRDS-shaped 500. For example, an input the engine rejects (an out-of-scope Part 2 chain). | Add a youth handler for engine failures with a YJP-shaped error, and run the DTO-relevant booking-level validators first. |
| 2 | low | style | `…/service/TransformFunctions.kt:326` | `BookingAssembler.deductionFor` is now also used for additions (UAL, ADA, …) and booking-level adjustments, where `sentenceDate` is really the adjustment's own `fromDate`. Behaviour is identical (proved by test), but the name is misleading for CRDS reviewers. | Rename to something neutral (e.g. `adjustmentFor`), or call it only in the sentence-linked case. Agree with the CRDS team. |
| 3 | low | bug | `…/youth/service/YouthDtoRequestValidator.kt:40-55` | The pre-PCSC rule and remand checks look only at term 0, where deductions are attached (as in the YJP API). In a chain where a later term has an earlier `from` date, the engine's combined term starts earlier than term 0. | Decide P2.2 (which date anchors a chain), then validate against it. |
| 4 | low | bug | `…/youth/service/YouthEngineInputMapper.kt:46,58`, `…/youth/service/YouthDtoCalculationService.kt:27` | `!!` on `remandAdjustment`, `dateOfBirth` and `erdEligible` relies on the validator having run first. Safe in the current flow, but brittle. | Have the validator return a validated input type with non-null fields. |
| 5 | nit | style | `…/youth/service/YouthEngineInputMapper.kt:32` | `lineSequence = index + 1` is a NOMIS-style field set only for ordering. It's not known whether the engine needs it. | Check, and drop it if not needed. |
| 6 | nit | tests | `src/test/…/youth/YouthDtoParityTest.kt` | Parity compares 14 date and status fields, not the full YJP body (wording is out of scope). | Extend when the wording is added. |

Security: the endpoint has `@PreAuthorize`; `ResourceServerConfiguration` is unchanged; `offenderName` is accepted but never used, logged or stored; the offender reference is a random UUID. Data: no migrations, no entities, nothing saved. Tests: every behaviour change has a test.

## 10. Needs manual validation

- ⚠️ **UNVERIFIED:** the `public.ecr.aws` LocalStack image behaves exactly like the Docker Hub one in CI. — *Basis:* identical manifest-list digest. — *To verify:* a run on the real CI pipeline.
- ⚠️ **UNVERIFIED:** the engine needs no other NOMIS-only field for DTO bookings beyond what the mapper sets. — *Basis:* 9 parity cases and 1 consecutive case ran without error. — *To verify:* the wider parity suite (X5), including chains with different `from` dates.
- Decisions for humans (unchanged from proposal §6): M1, M2, M3, and the rename in finding 2 with the CRDS team.

## 11. Architect review (2 December 2026)

`software-architect` reviewed this spike against ADR-001 in the design proposal (`youth-dto-crds-design-proposal.md`, §5). It reads code only; it can't build or run tests.

**Verdict:** ADR-001 can go to the CRDS team, but fix two things in the part CRDS will review first. The NOMIS route is unchanged: every value passed is the same as before.

### 11.1 Confirmed

- **No change to existing behaviour:**
  - Sentence IDs come from the same key, so the UUIDs are identical.
  - Consecutive links, durations, every NOMIS-specific field and the pre-PCSC condition are unchanged.
  - `Adjustment(...).copy(additionalInfo = …)` is exactly the same as the original constructor call, because `Adjustment` is a plain data class (`model/Adjustment.kt:6-12`).
- **Dependencies go one way only.** No validator beans or global error handlers have leaked from `youth/`.
- **Mostly as ADR-001 described,** apart from the two deviations in 11.2.

### 11.2 Main finding: the adjustment part of the patch shares no rule

- `BookingAssembler.deductionFor` only wraps the `Adjustment` constructor with new parameter names (`service/BookingAssembler.kt:62-72`).
- The youth mapper still chooses the date itself (`sentenceDate = firstSentenceDate`, `youth/service/YouthEngineInputMapper.kt:43-44`).
- So the remand trap is **not** handled in one place, which is what ADR-001 §4.4 and §5.3 promise.
- It's also why the name is misleading: the NOMIS route now uses `deductionFor` for UAL and booking-level adjustments too.
- **Second deviation:** there's no `AdjustmentInput`, the neutral adjustment input ADR-001 describes.

### 11.3 Fix before showing CRDS

1. **The adjustment change,** one of three ways, in order of preference:
   - **a)** Remove it from the patch. Youth builds `Adjustment(appliesToSentencesFrom = sentence.sentencedAt, …)` from the sentence it has already built. CRDS gets a smaller change, and there's nothing to name.
   - **b)** Change it so it holds the rule: `deductionFor(sentence, …)` takes the date from the sentence it's given.
   - **c)** Keep it, with a neutral name.
2. **Give the UUID scheme one source.** `generateUUIDForSentence` (`TransformFunctions.kt:298`) and `BookingAssembler.sentenceId` now duplicate it.
3. **Make ADR-001 describe what was built,** or change the code to match the ADR.

### 11.4 Fix before a real youth pull request

| Severity | Finding |
|---|---|
| High | **Errors.** Errors from the engine or the translator come back as CRDS error responses, not `{errors}`. The catch-all is at `config/ControllerAdvice.kt:149`. |
| High | **Case G.** Its result depends on *not* running the booking-level validators. Once they're added, as ADR §5.2 plans, `ValidateSentenceHasNotBeenExtinguished` may turn case G into a 400. Decide this together with M2. |
| Medium | **The isolation test contradicts the ADR.** It fails on any reference to the validator package (`YouthIsolationTest.kt:36`), but the ADR plans to *use* those validators. The rule should be "must not implement", not "must not reference". |
| Medium | **Deduction totals.** The remand and tagged bail totals come from the request, not the engine. If the engine dropped a deduction, the response would still report it. |
| Medium | **Response shape.** Not yet YJP-compatible: `null` vs `0` for uncalculated dates, one entry per term, and the wording still to do. This is the biggest piece of Part 1 left to build. |
| Low | `!!` used instead of a validated input type |
| Low | Some checks look only at the first term |
| Low | Missing nested fields get a generic error |

### 11.5 Not checked by the architect

- **Test results:** the counts and the ktlint result in §5 are the engineer's word, because the architect can't run Gradle.
- **Case G:** whether it would actually return a 400.
- **Outside calls:** whether the engine makes database or outbound calls for a youth booking, beyond the bank holiday table we already know about.
