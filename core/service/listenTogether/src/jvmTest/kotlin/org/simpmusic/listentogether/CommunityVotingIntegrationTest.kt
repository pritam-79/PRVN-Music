package org.simpmusic.listentogether

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Full multi-client WebSocket integration tests against the real authoritative
 * [ListenTogetherHostServer] & [ListenTogetherClient] transport.
 *
 * Covers:
 * 1. Host + Authorized Guest + Unauthorized Guest control enforcement (`HOST_ONLY`, `APPROVED_MEMBERS`, `EVERYONE`).
 * 2. Revoking control immediately blocks subsequent playback mutations server-side.
 * 3. Server-authoritative community voting: single-vote per account, vote toggle/removal, duplicate track protection,
 *    deterministic tie-breaking (`voteCount DESC, submittedSeq ASC, suggestionId ASC`), and popping winning track.
 * 4. Public vs private room discovery (`LIST_PUBLIC_ROOMS`).
 * 5. Client reconnection preserving room identity & voting queue.
 * 6. Blocklist enforcement rejecting blocked usernames.
 */
class CommunityVotingIntegrationTest {
    private suspend fun <T> eventually(
        timeoutMs: Long = 10_000L,
        predicate: () -> T?,
    ): T? =
        withTimeoutOrNull(timeoutMs) {
            while (true) {
                predicate()?.let { return@withTimeoutOrNull it }
                delay(40)
            }
            @Suppress("UNREACHABLE_CODE")
            null
        }

    private fun newSession(
        url: String,
        version: String,
    ): ListenTogetherSession =
        ListenTogetherSession(
            ListenTogetherClient(
                clientVersion = version,
                userAgent = "PRVNMusic/17.0 ($version; JVM Test)",
                serverUrl = { url },
            ),
        )

    @Test
    fun multiClientPermissionsVotingDiscoveryBlocklistAndReconnectWorkOverRealWebSockets(): Unit = runBlocking {
        val server = ListenTogetherHostServer(initialPort = 0, serverVersion = "PRVN-17.0-Test")
        server.start()

        val host = newSession(server.wsUrl, "host")
        val authorizedGuest = newSession(server.wsUrl, "auth-guest")
        val unauthorizedGuest = newSession(server.wsUrl, "unauth-guest")
        val blockedClient = newSession(server.wsUrl, "blocked")

        try {
            host.connect()
            authorizedGuest.connect()
            unauthorizedGuest.connect()
            blockedClient.connect()

            assertNotNull(eventually { host.state.value.isConnected.takeIf { it } }, "Host failed to connect")
            assertNotNull(eventually { authorizedGuest.state.value.isConnected.takeIf { it } }, "Auth guest failed to connect")
            assertNotNull(eventually { unauthorizedGuest.state.value.isConnected.takeIf { it } }, "Unauth guest failed to connect")
            assertNotNull(eventually { blockedClient.state.value.isConnected.takeIf { it } }, "Blocked client failed to connect")

            // Host creates a public room
            host.createRoom(username = "Pritam", isPublic = true, roomName = "Late Night Vibes")
            val code = assertNotNull(eventually { host.state.value.roomCode }, "Room code missing")
            assertTrue(host.state.value.isHost)

            // Sync blocklist onto server
            host.syncBlocklist(listOf("Spammer"))

            // Discovery returns public room to guests
            unauthorizedGuest.refreshPublicRooms()
            val discovered = eventually { unauthorizedGuest.state.value.publicRooms.firstOrNull { it.roomCode == code } }
            assertNotNull(discovered)
            assertEquals("Late Night Vibes", discovered.roomName)
            assertEquals("Pritam", discovered.hostUsername)

            // Blocked user is rejected on server
            blockedClient.joinRoom(code, "Spammer")
            val blockedErr = eventually { blockedClient.state.value.error }
            assertNotNull(blockedErr)
            assertTrue("blocked" in blockedErr.lowercase())
            blockedClient.clearError()

            // Approved and unauthorized guests join and get approved by host
            authorizedGuest.joinRoom(code, "Alice")
            val reqAlice = assertNotNull(eventually { host.state.value.joinRequests.firstOrNull { it.username == "Alice" } })
            host.approveJoin(reqAlice.userId)
            assertNotNull(eventually { (authorizedGuest.state.value.roomCode == code).takeIf { it } })

            unauthorizedGuest.joinRoom(code, "Bob")
            val reqBob = assertNotNull(eventually { host.state.value.joinRequests.firstOrNull { it.username == "Bob" } })
            host.approveJoin(reqBob.userId)
            assertNotNull(eventually { (unauthorizedGuest.state.value.roomCode == code).takeIf { it } })

            // In HOST_ONLY mode, unauthorized guest attempting CHANGE_TRACK is rejected server-side
            val forgedTrack = TrackInfo(id = "rogue_track", title = "Rogue", artist = "Bob", duration = 180_000L)
            unauthorizedGuest.sendPlaybackAction(PlaybackActions.CHANGE_TRACK, "rogue_track", 0L, forgedTrack)
            val permErr = eventually { unauthorizedGuest.state.value.error }
            assertNotNull(permErr)
            assertTrue("permission" in permErr.lowercase())
            unauthorizedGuest.clearError()

            // Host grants APPROVED_MEMBERS permission and promotes Alice specifically
            host.setRoomPermission(RoomPermissions.APPROVED_MEMBERS)
            val aliceMemberId = authorizedGuest.state.value.selfUserId
            host.grantControl(aliceMemberId)
            assertNotNull(eventually { authorizedGuest.state.value.canControlPlayback.takeIf { it } })
            assertFalse(unauthorizedGuest.state.value.canControlPlayback)

            // Approved Alice CAN play a track and ALL clients receive it without pausing
            val track1 = TrackInfo(id = "trk_01", title = "Midnight City", artist = "M83", duration = 240_000L)
            authorizedGuest.sendPlaybackAction(PlaybackActions.CHANGE_TRACK, track1.id, 0L, track1)
            authorizedGuest.sendPlaybackAction(PlaybackActions.PLAY, "", 12_000L, null)
            val hostTrack = eventually { host.state.value.currentTrack?.takeIf { it.id == "trk_01" } }
            val bobPlaying = eventually { unauthorizedGuest.state.value.isPlaying.takeIf { it } }
            assertNotNull(hostTrack)
            assertNotNull(bobPlaying)

            // Host revokes Alice -> Alice immediately loses server control
            host.revokeControl(aliceMemberId)
            assertNotNull(eventually { (!authorizedGuest.state.value.canControlPlayback).takeIf { it } })
            authorizedGuest.sendPlaybackAction(PlaybackActions.PAUSE, "", 15_000L, null)
            assertNotNull(eventually { authorizedGuest.state.value.error })
            authorizedGuest.clearError()

            // Community Voting: Bob & Alice submit songs; duplicate candidate rejected
            val songA = TrackInfo(id = "cand_A", title = "First Tied Track", artist = "Artist A", duration = 200_000L)
            val songB = TrackInfo(id = "cand_B", title = "Second Tied Track", artist = "Artist B", duration = 210_000L)
            val songC = TrackInfo(id = "cand_C", title = "Winner Track", artist = "Artist C", duration = 190_000L)

            unauthorizedGuest.suggestTrack(songA)
            assertNotNull(eventually { host.state.value.suggestions.firstOrNull { it.track.id == "cand_A" } })

            // Spamming duplicate track id is rejected server-side
            authorizedGuest.suggestTrack(songA)
            val dupErr = eventually { authorizedGuest.state.value.error }
            assertNotNull(dupErr)
            assertTrue("already" in dupErr.lowercase())
            authorizedGuest.clearError()

            authorizedGuest.suggestTrack(songB)
            authorizedGuest.suggestTrack(songC)
            assertNotNull(eventually { (host.state.value.suggestions.size == 3).takeIf { it } })
            assertNotNull(eventually { (unauthorizedGuest.state.value.suggestions.size == 3).takeIf { it } })

            // Initially each candidate has 1 vote (submitter); cand_A has earlier submittedSeq than cand_B!
            val sugA = host.state.value.suggestions.first { it.track.id == "cand_A" }.suggestionId
            val sugB = host.state.value.suggestions.first { it.track.id == "cand_B" }.suggestionId
            val sugC = host.state.value.suggestions.first { it.track.id == "cand_C" }.suggestionId

            // Host & Bob vote for songC -> songC gets 3 unique votes (Author + Host + Bob)
            host.voteSuggestion(sugC, host.state.value.selfUserId)
            unauthorizedGuest.voteSuggestion(sugC, unauthorizedGuest.state.value.selfUserId)
            val leader = eventually {
                host.state.value.suggestions.firstOrNull()?.takeIf { it.track.id == "cand_C" && it.voteCount == 3 }
            }
            assertNotNull(leader, "songC should lead cleanly with 3 votes")

            // Bob removes his vote on songC -> songC drops cleanly to 2 votes
            unauthorizedGuest.voteSuggestion(sugC, unauthorizedGuest.state.value.selfUserId)
            assertNotNull(eventually { host.state.value.suggestions.firstOrNull { it.suggestionId == sugC && it.voteCount == 2 } })

            // Re-vote on songC -> back to 3 votes and verify tie-breaker between cand_A and cand_B (both 1 vote, A before B)
            unauthorizedGuest.voteSuggestion(sugC, unauthorizedGuest.state.value.selfUserId)
            assertNotNull(eventually { host.state.value.suggestions.firstOrNull { it.suggestionId == sugC && it.voteCount == 3 } })
            assertNotNull(eventually { unauthorizedGuest.state.value.suggestions.firstOrNull { it.suggestionId == sugC && it.voteCount == 3 } })
            val snapshotIds = unauthorizedGuest.state.value.suggestions.map { it.suggestionId }
            assertEquals(listOf(sugC, sugA, sugB), snapshotIds)

            // Host pops winning candidate -> everyone transitions to Winner Track and songC is removed from candidates
            host.playWinningCandidate()
            assertNotNull(eventually {
                unauthorizedGuest.state.value.currentTrack?.takeIf { it.id == "cand_C" }
            })
            assertNotNull(eventually {
                unauthorizedGuest.state.value.isPlaying.takeIf { it }
            })
            assertNotNull(eventually { (host.state.value.suggestions.size == 2).takeIf { it } })

            // Guest clock + REQUEST_SYNC check
            unauthorizedGuest.requestSync()
            delay(150)
            assertTrue(unauthorizedGuest.state.value.currentTrack?.id == "cand_C")

            // Simulate TCP drop and verify automatic RECONNECT restores room, track, and voting queue
            server.dropClientConnectionsForTest()
            assertNotNull(
                eventually(timeoutMs = 15_000L) {
                    authorizedGuest.state.value.takeIf {
                        it.isConnected &&
                            it.roomCode == code &&
                            it.currentTrack?.id == "cand_C" &&
                            it.suggestions.size == 2
                    }
                },
                "Authorized guest should reconnect seamlessly with room state and voting queue intact",
            )
            assertNotNull(
                eventually(timeoutMs = 15_000L) {
                    host.state.value.takeIf {
                        it.isConnected &&
                            it.roomCode == code &&
                            it.members.any { m -> m.username == "Alice" && m.isConnected }
                    }
                },
                "Host should also reconnect cleanly and observe Alice connected again",
            )
        } finally {
            host.release()
            authorizedGuest.release()
            unauthorizedGuest.release()
            blockedClient.release()
            server.stop()
        }
    }

    @Test
    fun legacyUpstreamV2RelayDoesNotEmitExtensionErrors(): Unit = runBlocking {
        val legacyRelay = ListenTogetherHostServer(initialPort = 0, serverVersion = "2")
        legacyRelay.start()
        val host = newSession(legacyRelay.wsUrl, "v2-compat")
        try {
            host.connect()
            assertNotNull(eventually { host.state.value.isConnected.takeIf { it } }, "Host failed to connect to v2 relay")
            host.createRoom(username = "Pritam", isPublic = true, roomName = "Upstream Compat")
            val code = assertNotNull(eventually { host.state.value.roomCode }, "Room creation failed on v2 relay")
            host.refreshPublicRooms()
            host.syncBlocklist(listOf("Spammer"))
            host.playWinningCandidate()
            delay(350)
            assertEquals(code, host.state.value.roomCode)
            assertEquals(null, host.state.value.error)
        } finally {
            host.release()
            legacyRelay.stop()
        }
    }
}
