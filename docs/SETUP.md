# CCUpdates v1.0.0 - setup

Paper 1.16.5 (build 794), Java 17. Soft-depends: ZNPCsPlus (NPC), CCCrates / CCRewards (via API only).

1. Drop `CCUpdates-1.0.0.jar` into `plugins/` and restart once. Files appear in `plugins/CCUpdates/`:
   `config.yml` (behaviour), `updates.yml` (all changelog text), `npc.yml`, `seen.yml`.
2. Permissions (LuckPerms): `ccupdates.use` is on for everyone by default. Give your owner group
   `ccupdates.owner`, e.g. `lp group ccsmp_owner permission set ccupdates.owner true`.
   Optional hard lock: put your UUID under `owner.uuids` in `config.yml`.
3. Stand where you want the NPC and run `/updates setup` (owner only). `/updates setup remove` deletes it.
   With ZNPCsPlus present it tries ZNPCsPlus first, verifies the NPC exists, and otherwise falls back to a native
   villager (you are told which). Right-click opens the book.
4. Text changes never need a restart: edit `updates.yml` / `config.yml` (in-game GUI, CCBridge, or any editor);
   they are picked up automatically within ~5s or with `/updates reload`. A broken file is rejected and the last
   good data stays live.

Commands: `/updates` `/changelog` (everyone) - `/updates reload` - owner: `admin`, `setup [remove]`, `list`,
`verify <id> [note]`, `publish <id>`, `hide|show <id>`, `remove <id>`.

Releasing an update: it must be `verified` first (`/updates verify <id>` after confirming it works live, or via API
`release()` which proves enabled + version). `publish` then flips it to Released and announces it. Unverified
entries can never display as Released.

CCBridge editing: `read_file`/`edit_file` on `plugins/CCUpdates/updates.yml` (keep `id` keys unique and quoted dates
`'YYYY-MM-DD'`), then `/updates reload` (or wait for auto-reload).
