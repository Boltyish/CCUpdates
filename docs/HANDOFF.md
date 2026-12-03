# CCUpdates v1.0.0 - handoff

## State
- Source: Boltyish/CCUpdates, branch `claude/jolly-carson-s21w96`. Build `mvn package` (Java 17, Paper API 1.16.5; server is Paper git-Paper-794).
- Release: Boltyish/CCReleases `CCUpdates/1.0.0/` - `CCUpdates-1.0.0.jar`, `CCUpdates-API-1.0.0.jar` + `.sha256` each.
  The first 1.0.0 jar had a plugin.yml quoting bug (failed to load); it was replaced in place before anyone else used it.
  Current SHA-256 (plugin): `f93e6a14ce4e6e7b33ac208c067b8f636400a1ee73bb74808661a5ac67826d6d`.
- 35 focused tests: pagination, permissions, persistence, duplicates, reload, NPC provider policy, API registration/idempotency, shipped plugin.yml/config/seed parsing.

## Live status
Deployed 16:15 UTC 2026-12-03 after an announced restart: `CCUpdates 1.0.0 enabled: 19 entries, API v1`, no updates.yml warnings. Entry `ccupdates-1-0-0` was verified (plugin enabled live; book/NPC not yet tested in-game) and published, which announced it to online players.

## What is verified vs not
- Verified by tests/build: store, idempotent API, release rules, pagination, access policy, resource parsing, Java 17 bytecode.
- NOT verifiable offline (needs the live server): book rendering/click pages, admin GUI, villager NPC, hologram, join notice.
- ZNPCsPlus: its API artifact is unreachable from the build host, so the ZNPCsPlus path is command-driven and
  self-checking (create -> reflective registry check -> fallback to a native villager). Command templates in
  `config.yml` (`npc.znpcsplus.*`) are best-effort defaults for 2.x and are UNVERIFIED against 2.0.0.
  If `/updates setup` reports it fell back to a villager, fix the templates or leave `npc.provider: native`.

## Owner to-do
1. `lp group ccsmp_owner permission set ccupdates.owner true` (not done by me).
2. `/updates setup` at the desired spot; right-click to test.
3. Review seeded `updates.yml`: texts are paraphrased from the baseline; `hearts-arise` ("10 hearts, 5-20") is my reading of "10/5-20".
4. "CCIS" was not defined anywhere I could reach; I followed the CCReleases layout and CC naming. Send the spec if it differs.
5. CCCrates 1.0.0 shows IN_DEVELOPMENT. It was loaded at the 15:36 restart, but you asked for release only after verified live deployment: run `/updates verify cccrates-1-0-0` then `/updates publish cccrates-1-0-0` (or let CCCrates call `release()`).
6. CCRewards is not on the server and has no CCReleases entry yet; its seed entry is IN_DEVELOPMENT. Coordinate its restart separately.
