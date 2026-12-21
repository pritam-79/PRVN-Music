package com.maxrave.spotify

import com.maxrave.spotify.auth.SpotifyAuthException
import com.maxrave.spotify.auth.SpotifyOAuth
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SpotifyOAuthTest {
    @Test
    fun codeChallengeMatchesRfc7636KnownVector() {
        // RFC 7636 Appendix B exact PKCE S256 test vector
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expected = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expected, SpotifyOAuth.codeChallenge(verifier))
    }

    @Test
    fun newLoginBuildsValidPkceRequestAndRejectsInvalidClientId() {
        assertFailsWith<IllegalArgumentException> {
            SpotifyOAuth.newLogin(clientId = "")
        }
        assertFailsWith<IllegalArgumentException> {
            SpotifyOAuth.newLogin(clientId = "bad_client!")
        }

        val req1 = SpotifyOAuth.newLogin(clientId = "0123456789abcdef0123456789abcdef")
        val req2 = SpotifyOAuth.newLogin(clientId = "0123456789abcdef0123456789abcdef")

        assertNotEquals(req1.codeVerifier, req2.codeVerifier)
        assertNotEquals(req1.state, req2.state)
        assertTrue(req1.codeVerifier.length >= 43)
        assertTrue(req1.authorizeUrl.startsWith("https://accounts.spotify.com/authorize?"))
        assertTrue("code_challenge_method=S256" in req1.authorizeUrl)
        assertTrue("client_id=0123456789abcdef0123456789abcdef" in req1.authorizeUrl)
        assertTrue("client_secret" !in req1.authorizeUrl)
    }

    @Test
    fun completeLoginRejectsMismatchedStateOrDeniedError() = runBlocking {
        val req = SpotifyOAuth.newLogin(clientId = "0123456789abcdef0123456789abcdef")

        assertFailsWith<SpotifyAuthException> {
            SpotifyOAuth.completeLogin("prvnmusic://spotify-auth?code=abc&state=wrong_state", req)
        }

        val err = assertFailsWith<SpotifyAuthException> {
            SpotifyOAuth.completeLogin("prvnmusic://spotify-auth?error=access_denied&state=${req.state}", req)
        }
        assertTrue(err.invalidGrant)
        assertTrue("access_denied" in err.message.orEmpty())
    }

    @Test
    fun capabilityMatrixMarksUnsupportedFeaturesHonestly() {
        val caps = SpotifyOAuth.capabilityMatrix()
        assertFalse(caps.first { "Canvas" in it.feature }.supported)
        assertFalse(caps.first { "DRM" in it.feature }.supported)
        assertTrue(caps.first { "PKCE" in it.feature }.supported)
    }
}
