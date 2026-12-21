# PHASE357 — KeeyX Match Statistics v1

**Status:** Product/UI specification approved; implementation and verification pending.  
**Branch:** `KeeyX-Update`  
**Scope:** Native Android Java match report and match-statistics persistence. No changes to `main`.

## 1. Product goals

- Present a complete, readable post-match report for X LEGACY and any other mode only where its own match engine/data contract supports it.
- Keep match facts traceable to the match simulation or live-play engine.
- Persist a versioned snapshot for completed matches so a report can be reopened consistently.
- Never mix Offline save statistics with server-authoritative Online League or All Rank statistics.
- Preserve existing match flow, results, career records, and `.Xsave` compatibility.

## 2. Report navigation

Use five native tabs:

1. **Overview** — score, teams, result, possession, shots, shots on target, passes/accuracy, corners, and Man of the Match.
2. **Attack** — goals, total shots, on-target/off-target/blocked shots, xG, corners, offsides, fouls won, free kicks, penalties, and shot map where event coordinates exist.
3. **Passing** — attempted/accurate passes, pass accuracy, key passes, through balls, long balls, crosses and successful crosses.
4. **Defense** — tackles/successful tackles, interceptions, clearances, blocks, recoveries, duels, possession lost, and goalkeeper statistics.
5. **Players** — player rating, minutes, goals, assists, shots, passing, defensive contributions, fouls/cards, and goalkeeper actions where tracked.

The Overview tab must remain useful when advanced event data is unavailable. Tabs/rows with no supported data should be hidden or explicitly marked unavailable, not populated with estimates.

## 3. Metric catalogue and provenance

### Match overview
- Possession percentage
- Total shots; shots on target; shots off target; blocked shots
- Goals; corners
- xG (only if a documented chance-quality model exists)
- Offsides, fouls, yellow/red cards, free kicks and penalties (only when match events are recorded)

### Passing
- Pass attempts, completed passes, pass accuracy
- Key passes, through balls, long balls, crosses, successful crosses
- Derived accuracy = completed passes / pass attempts × 100; show unavailable when attempts are zero or data is missing.

### Defense
- Tackles and successful tackles
- Interceptions, clearances, blocks, ball recoveries
- Aerial/ground duels won (only if attempts and wins are recorded)
- Possession lost

### Goalkeepers
- Saves, goals conceded, clean sheet
- Save percentage (only with a valid shots-on-target-against denominator)
- Punches, high claims and penalties saved only when explicitly tracked.

### Player report
- Rating, minutes played, goals, assists, shots, shots on target
- Passes attempted/completed, key passes
- Tackles, interceptions, recoveries, duels won, possession lost
- Fouls and cards; goalkeeper saves/conceded where applicable
- Distance covered only if the engine records player movement over time.

### Analysis visuals
- Shot map requires recorded shot coordinates.
- Heat map requires recorded player positions over time.
- Passing map requires recorded pass start/end coordinates.
- Match momentum requires timestamped events or periodic match-state samples.
- First/second-half splits require event timestamps or reliable period counters.

## 4. Data rules

Every displayed metric must have one provenance class:
- **ACTUAL:** directly counted by the match engine/event stream.
- **DERIVED:** deterministic formula over actual persisted values; document the formula and denominator.
- **UNAVAILABLE:** not recorded, invalid, or not supported by that match version.

Do not use zero as a substitute for missing data. Preserve a distinction between a real zero and unavailable/null. Do not backfill historical matches with invented or inferred values. Historical reports without a statistics snapshot show “Statistik tidak tersedia untuk pertandingan ini.”

## 5. Persistence contract

Introduce a versioned match-statistics snapshot associated with a stable match/game ID:
- schema/version
- match ID, mode, season/competition and round identifiers where available
- home/away team IDs and final score
- capture timestamp and engine/statistics source version
- team-level metrics
- player-level metrics keyed by stable player ID
- event/coordinate data only when actually emitted by the engine
- explicit availability/provenance metadata for each metric group

Write the snapshot atomically with the completed match result, or use a recoverable transaction/outbox pattern so result and stats cannot silently diverge. A failed stats write must be visible and recoverable; it must not fabricate a successful report. Keep Online data server-authoritative and separate from Offline `.Xsave` data. Do not store Online competitive results as trusted client-authored facts.

## 6. Existing-source audit baseline

The current audit found:
- `MatchStats` already counts possession, shots, on-target shots, passes/completions, tackles, saves, corners, goals, and several player counters.
- `PlayMatch` and `LiveMatchSim` expose in-memory `MatchStats` for the current report.
- `MatchDay.playNextRound` persists the result and limited user/CPU player data, but the audit did not find a persisted complete team/player MatchStats snapshot in the played-match ledger.
- `SeasonData` reads existing played-match and player records; no complete persisted match-statistics ledger was verified.
- Therefore, the current report can display in-session counters, but reopening a historical match with the full report is not yet proven.

This is an audit baseline, not a claim that every field above is implemented.

## 7. Implementation order

1. Re-audit all match result paths: live play, skip/simulation, CPU fixtures, abandoned/interrupted matches, and match completion.
2. Define and test the versioned statistics snapshot and stable match ID.
3. Persist only metrics actually emitted by each path; distinguish unavailable from zero.
4. Add backward-compatible loading for old matches with no snapshot.
5. Build the five-tab native UI using the same snapshot model.
6. Add tests for formulas, missing data, duplicate writes, atomicity/recovery, old-save compatibility, and mode isolation.
7. Verify Gradle build, unit tests, and portrait/landscape device rendering before marking complete.

## 8. Acceptance criteria

- A completed match can be reopened with exactly the statistics captured at completion.
- Live-play and simulation paths never silently report different definitions for the same metric.
- Missing/unsupported data is labelled unavailable, never fabricated.
- Historical matches without snapshots remain readable and are not assigned fake stats.
- Offline `.Xsave`, Online League, and All Rank data remain isolated.
- Existing match results, career totals, player identities and save compatibility are preserved.
- UI is native Android Java; no WebView/HTML/JavaScript UI is introduced.

## 9. Current status

Specification approved and recorded. No match-statistics implementation or test result is claimed by this document.