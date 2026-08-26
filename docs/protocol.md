# Protocol v1

Fabric connects to `ws://127.0.0.1:8765/ws/generate` and sends exactly one request:

```json
{"protocol_version":1,"request_id":"550e8400-e29b-41d4-a716-446655440000","prompt":"カレーを追加して","world_id":"world_a41e67"}
```

Progress events may repeat by stage:

```json
{"protocol_version":1,"type":"progress","request_id":"550e8400-e29b-41d4-a716-446655440000","stage":"generating_texture","progress":60,"message":"テクスチャを生成しています..."}
```

Completion means “prepared for client reload,” not yet committed:

```json
{"protocol_version":1,"type":"completed","request_id":"550e8400-e29b-41d4-a716-446655440000","generated_item":{"schema_version":1,"id":"curry_a41e67","type":"food"},"texture_url":"/generations/550e8400-e29b-41d4-a716-446655440000/texture.png"}
```

After the resource reload, Fabric calls `POST /generations/{request_id}/commit`; on failure or
cancellation it calls `DELETE /generations/{request_id}`. Errors are terminal:

```json
{"protocol_version":1,"type":"error","request_id":"550e8400-e29b-41d4-a716-446655440000","code":"PROVIDER_TIMEOUT","message":"AIサービスが時間内に応答しませんでした。もう一度お試しください。","details":{}}
```

Management routes are `GET /health`, `GET /worlds/{world_id}/items`,
`GET|DELETE /worlds/{world_id}/items/{item_id}`, and `POST /worlds/{world_id}/undo`.
Unknown protocol or schema versions are rejected. Any breaking wire change requires incrementing
`protocol_version`; additive optional fields may remain in version 1 only when older consumers can
ignore them safely.
