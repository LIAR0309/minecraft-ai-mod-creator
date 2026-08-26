# Security

- The sidecar refuses non-loopback bind hosts and exposes no remote-network mode in the MVP.
- `OPENAI_API_KEY` is read from the process environment only. It is not written to Minecraft
  config, world data, history, protocol responses, or logs.
- Model output is data only. No generated Java, Python, shell, reflection, compilation, `eval`, or
  arbitrary network/filesystem operation is supported.
- OpenAI system instructions and user content are separate. Strict Structured Outputs are parsed
  into Pydantic models and then pass deterministic intent, semantic, allow-list, and balance rules.
- Display names never become paths. IDs are system-generated lowercase ASCII and validated before
  joining a resolved world/asset path; traversal and oversized payloads are rejected.
- Texture decoding enforces a byte/pixel budget, validates PNG output, and normalizes to 32×32 RGBA.
- WebSocket events are request-ID correlated, versioned, bounded, and terminal failures do not
  commit. HTTP and provider calls use finite timeouts and bounded retries.

This is a single-player localhost product. Multiplayer authority, authentication, and distribution
of assets are intentionally outside the MVP.
