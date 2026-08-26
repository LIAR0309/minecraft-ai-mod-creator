# Persistence

The sidecar stores authoritative data under its configured data root, partitioned by a safe hash
of the unique single-player save-directory name:

```text
world_<hash>/
  registry.json
  history.json
  assets/textures/item/<generated_id>.png
  backups/
```

`registry.json` and `history.json` contain `schema_version: 1`. Implicit legacy v0 registry data is
migrated to v1; unknown future versions fail explicitly. JSON writes use a same-directory temporary
file, flush plus `fsync`, and atomic replacement. Mutating operations take rollback snapshots and
restore registry, history, and texture together if any write fails. Timestamped backups support
recovery and delete undo.

The client-side directory resource pack is a cache of committed textures/models. On client start it
is re-enabled and reloaded without calling an AI provider. On world join, Fabric fetches that world's
registry, synchronizes the known-ID set, and restores missing committed assets. Existing stacks keep
their generated ID and per-stack components across save/reload. A deleted or unknown ID becomes an
inert fallback; undo downloads the restored asset and rehydrates matching inventory stacks.
