# Architecture

```mermaid
flowchart LR
    U[Player /ai prompt] --> F[Fabric command]
    F -->|Protocol v1 WebSocket| A[FastAPI sidecar]
    A --> L[LLMProvider]
    A --> T[TextureProvider]
    L --> V[Strict schema + balance + semantic validation]
    T --> P[Pillow PNG processor]
    V --> S[Staging transaction]
    P --> S
    S -->|clientbound bounded payload| R[Generated resource pack]
    R --> X[Client resource reload]
    X -->|success acknowledgement| C[Atomic commit]
    C --> W[World registry + history + assets + backups]
    C --> I[Generated ItemStack]
```

The domain models do not depend on providers, storage, FastAPI, or Minecraft. Providers return a
draft only; system-owned code creates IDs and metadata and controls execution. Minecraft registers
only `generated_food` and `generated_item` at startup. Each stack stores `generated_item_id` and
validated runtime components, while `ITEM_MODEL` selects the generated model.

Generation is a two-phase transaction. The sidecar first writes a request-scoped staging manifest
and PNG. Minecraft downloads and reloads it. The commit endpoint atomically updates registry,
history, and the formal asset only after client acknowledgement. Disconnect, cancellation, failed
reload, validation error, or provider error removes staging and does not create a formal item.

World IDs are stable hashes of the unique save-directory name and all backend paths use restricted lowercase IDs.
The generated directory pack persists in Minecraft's resource-pack folder, while authoritative
specs and history are world-scoped under the sidecar data root.
