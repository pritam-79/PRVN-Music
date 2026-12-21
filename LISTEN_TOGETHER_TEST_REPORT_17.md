# PRVN Music 17.0 — Listen Together & Community Voting Test Report

**Module:** `core/service/listenTogether`  
**Transport & Engine:** `ListenTogetherClient` (Ktor WebSocket + ProtoBuf/gzip `MessageCodec` + `ServerClock`), `ListenTogetherSession`, `ListenTogetherHostServer` (authoritative JVM/Android WebSocket relay), and `ListenTogetherRoomEngine`.

---

## 1. Automated Multi-Client Integration Tests (`CommunityVotingIntegrationTest`)

Executed post-final-edit in `:listenTogether:jvmTest` (`task-15653`):
- **Module Result:** **7 suites, 18 tests executed, 0 failures, 2 skipped**
  *(The 2 skipped tests are `@Ignore` live tests in `LiveRoomSyncTest` pointing at remote `wss://metroserverx.meowery.eu/ws`.)*

Verified real-WebSocket multi-client behaviors (`CommunityVotingIntegrationTest`):
1. **`multiClientPermissionsVotingDiscoveryBlocklistAndReconnectWorkOverRealWebSockets`:**
   - **Public Discovery & Private Rooms:** Creating rooms, updating visibility (`UPDATE_ROOM_VISIBILITY`), querying `LIST_PUBLIC_ROOMS`.
   - **Host Permissions Enforcement (Server-Authoritative):** Tested `Host Only`, `Everyone`, and `Approved` control modes across 4 live WebSocket clients (`host`, `approved`, `voter`, `blocked` — confirming unauthorized clients receive `permission_denied` from `ListenTogetherRoomEngine`).
   - **Community Voting & Deterministic Tie-Breaking:** Track search nomination, duplicate nomination rejection (`duplicate_candidate`), single-vote-per-account updates/withdrawals, and server-side winner selection by highest vote count -> earliest `submittedSeq` -> deterministic tie-break via `PLAY_WINNING_CANDIDATE`.
   - **Blocklist & Reconnect:** Server-side blocklist synchronization (`UPDATE_BLOCKLIST`) and session-token reconnection (`RECONNECT`).
2. **`legacyUpstreamV2RelayDoesNotEmitExtensionErrors`:**
   - Connects a `ListenTogetherSession` to a simulated upstream `v2` server (`serverVersion = "2"`) and verifies `supportsPrvnExtensions()` suppresses PRVN-only frames (`LIST_PUBLIC_ROOMS`, `UPDATE_BLOCKLIST`, `UPDATE_ROOM_VISIBILITY`, `PLAY_WINNING_CANDIDATE`) and filters harmless optional-extension errors.
   - Concurrency hardening applied in `ListenTogetherSession.connect()`: `CoroutineStart.UNDISPATCHED` prevents fast handshakes from emitting `Connected` before `client.events.collect` begins.

---

## 2. Live Emulator Validation Against Upstream Relay (`wss://metroserverx.meowery.eu/ws`)

Tested on the rebuilt `PRVN-Music-17.0-Android-Universal.apk` on `emulator-5554` (Android 17):
- Connected cleanly to `PRVN Community Relay · 2` (`07b_listen_together_connected.png`) with **zero** `"Unknown message type"` red error banner (fixing the earlier pre-patch `update_blocklist` toast shown prior to gating).
- Created live room **`L7E8 R6GX`** (`You are the host · 1 listening`, `07c_listen_together_room.png`) displaying `Suggest a Song for Voting`, `Public Discovery`, and `Room Permissions` (`Host Only`, `Everyone`, `Approved`) cleanly.
