# Generation pipeline

1. Fabric creates a UUID request ID and sends a protocol-v1 WebSocket request.
2. The sidecar normalizes the prompt, rejects unsupported intent, and checks exact duplicates.
3. `LLMProvider` returns a strict Pydantic `GeneratedItemDraft`; at most one bounded repair is
   attempted for a missing structured result.
4. System code assigns the safe generated ID and original-prompt metadata. Pydantic, semantic,
   effect allow-list, and rarity/balance checks run before any asset is accepted.
5. `TextureProvider` returns source bytes. Pillow validates the input, converts it to centered
   RGBA, downsamples to 32×32 with nearest-neighbor filtering, and encodes PNG.
6. Spec and texture are placed in a request-scoped staging directory. Progress and a temporary
   texture URL are sent to Fabric.
7. The client writes an item model and PNG into `file/aimodcreator-generated`, enables the pack,
   and performs a live resource reload off the server/network thread.
8. A successful client acknowledgement causes `POST /generations/{request_id}/commit`. Registry,
   history, formal texture, and backups are updated atomically; only then is the stack given.
9. Reload failure, disconnect, cancellation, timeout, validation error, or commit error aborts the
   staging directory. No formal registry entry is created.

The normal production path makes one structured-output LLM call and one image call. Provider SDK
retries are bounded; every Java and Python network operation has a timeout.
