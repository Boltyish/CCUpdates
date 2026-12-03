# CCUpdates API v1

Lightweight Bukkit service. Artifact `com.clarkcounty:ccupdates-api:1.0.0` (jar published next to the plugin in
CCReleases). Compile against it with scope `provided`; at runtime the classes come from the CCUpdates plugin, so
add `softdepend: [CCUpdates]` to your plugin.yml.

```java
Optional<UpdatesService> api = UpdatesApi.get();   // empty if CCUpdates is missing/disabled/other major version
```

| Method | Behaviour |
|---|---|
| `getApiVersion()` | `1`. Only breaking changes bump it; `UpdatesApi.get()` hides incompatible majors. |
| `register(Plugin, UpdateSpec)` | **Idempotent upsert by `id`.** Returns `CREATED`, `UPDATED`, `UNCHANGED` (identical content, no write), `PROTECTED_OWNER_EDITED` (owner edited the text by hand, yours is ignored), `REJECTED_REMOVED` (owner deleted that id), `REJECTED_FOREIGN` (another plugin owns it), `REJECTED_INVALID`. Never publishes. A requested `RELEASED` is stored as `IN_DEVELOPMENT`. A released entry is never downgraded by re-registering. |
| `release(Plugin, String id)` | Marks `RELEASED` and triggers the announcement/hologram. Succeeds only if the plugin owns the entry, is enabled on the live server, and (if the entry has a version) its version equals the plugin's. Else `NOT_VERIFIED`. Also: `ALREADY_RELEASED`, `NOT_FOUND`, `REMOVED`. |
| `find(id)`, `list()` | Read-only `UpdateView` snapshots (newest first). |

`UpdateSpec(id, title, version, date, endDate, status, description)`: `id` is `[a-z0-9][a-z0-9_-]{0,47}` and must
never change; `title` max 60 chars; description lines may use `&` colour codes; `date` null = undated (coming soon).

Rules of the road
1. Register on every enable (idempotent). Release only after your own post-deploy check passes.
2. Do not catch-and-retry `REJECTED_*`; they are decisions, not errors.
3. Wrap the integration so a missing CCUpdates never breaks your plugin - see
   `ccupdates-plugin/src/test/java/com/clarkcounty/ccupdates/example/ExampleIntegration.java` (compiled by the build).
4. Entries that exist in `updates.yml` with `plugin: <YourPlugin>` (the baseline seeds CCCrates, CCRewards,
   CCLobbyGuard, CCLifesteal, CCSMPControl) can be released by that plugin, but their text stays the owner's.

Version policy: additive changes (new methods with defaults, new enum values) keep `API_VERSION = 1`.
