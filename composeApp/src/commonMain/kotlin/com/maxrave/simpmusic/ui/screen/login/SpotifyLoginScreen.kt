package com.maxrave.simpmusic.ui.screen.login

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.maxrave.simpmusic.Platform
import com.maxrave.simpmusic.expect.ui.DesktopMiniPlayerClearance
import com.maxrave.simpmusic.expect.ui.VerticalScrollBar
import com.maxrave.simpmusic.extension.ultraThinBarStyle
import com.maxrave.simpmusic.getPlatform
import com.maxrave.simpmusic.ui.component.RippleIconButton
import com.maxrave.simpmusic.ui.icon.ArrowBackIosNew
import com.maxrave.simpmusic.ui.icon.Check
import com.maxrave.simpmusic.ui.icon.Close
import com.maxrave.simpmusic.ui.icon.ContentCopy
import com.maxrave.simpmusic.ui.icon.SimpIcons
import com.maxrave.simpmusic.ui.theme.typo
import com.maxrave.simpmusic.viewModel.LogInViewModel
import com.maxrave.simpmusic.viewModel.SpotifyLoginState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import simpmusic.composeapp.generated.resources.Res
import simpmusic.composeapp.generated.resources.log_in_to_spotify
import simpmusic.composeapp.generated.resources.login_success

private val CONTENT_MAX_WIDTH = 480.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyLoginScreen(
    innerPadding: PaddingValues,
    navController: NavController,
    viewModel: LogInViewModel = koinViewModel(),
    hideBottomNavigation: () -> Unit,
    showBottomNavigation: () -> Unit,
) {
    val hazeState = rememberHazeState()
    val session by viewModel.spotifySession.collectAsStateWithLifecycle()
    val loginState by viewModel.spotifyLoginState.collectAsStateWithLifecycle()
    val capabilities = remember { viewModel.spotifyCapabilities }

    val isDesktop = getPlatform() == Platform.Desktop
    val redirectUri = remember(isDesktop) { viewModel.spotifyRedirectUri(useDesktopLoopback = isDesktop) }
    var clientIdInput by rememberSaveable(session.configuredClientId) {
        mutableStateOf(session.configuredClientId)
    }
    var callbackInput by rememberSaveable { mutableStateOf("") }

    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(Unit) {
        hideBottomNavigation()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.resetSpotifyLoginState()
            showBottomNavigation()
        }
    }

    LaunchedEffect(loginState) {
        when (val s = loginState) {
            is SpotifyLoginState.AwaitingApproval -> uriHandler.openUri(s.authorizeUrl)
            is SpotifyLoginState.LoggedIn -> {
                viewModel.makeToast(getString(Res.string.login_success))
                navController.navigateUp()
            }
            is SpotifyLoginState.Failed -> viewModel.makeToast(s.message)
            else -> Unit
        }
    }

    val scrollState = rememberScrollState()
    val busy = loginState is SpotifyLoginState.CompletingLogin

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(innerPadding.calculateTopPadding() + 80.dp))

            Column(
                modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Status Card
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                RoundedCornerShape(16.dp),
                            ).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text =
                            if (session.loggedIn) {
                                "Connected via Official Spotify OAuth 2.0 PKCE"
                            } else {
                                "Official Spotify Web API (OAuth 2.0 PKCE)"
                            },
                        style = typo().titleSmall,
                        color = if (session.loggedIn) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (session.loggedIn) {
                        val accountLabel = session.displayName.ifBlank { session.userId.ifBlank { "Authorized Account" } }
                        val tierLabel = session.productTier.ifBlank { "Personal Development Mode" }
                        Text(
                            text = "Account: $accountLabel · Plan/Tier: $tierLabel",
                            style = typo().bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text =
                                "PRVN Music uses RFC 7636 PKCE without embedding any client secret or unofficial TOTP scraping.",
                            style = typo().bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Access Tier & Client ID setup
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Developer Access & Client ID",
                        style = typo().labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text =
                            "Personal Development Mode apps on the Spotify Developer Dashboard support up to 5 allowlisted users. " +
                                "Public multi-user onboarding requires Spotify Extended Quota / Business approval.",
                        style = typo().bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = clientIdInput,
                        onValueChange = { clientIdInput = it.trim() },
                        label = { Text("Spotify Client ID (public PKCE)") },
                        placeholder = { Text("32-character Client ID from developer.spotify.com") },
                        singleLine = true,
                        textStyle = typo().bodySmall,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Redirect URI to register in Spotify Dashboard:",
                                style = typo().labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = redirectUri,
                                style = typo().bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        RippleIconButton(
                            imageVector = SimpIcons.ContentCopy,
                            modifier = Modifier.size(28.dp),
                            fillMaxSize = true,
                            tint = MaterialTheme.colorScheme.onSurface,
                        ) {
                            clipboard.setText(AnnotatedString(redirectUri))
                            viewModel.makeToast("Redirect URI copied")
                        }
                    }
                }

                if (busy) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    Button(
                        onClick = { viewModel.startSpotifyLogin(clientIdInput, useDesktopLoopback = isDesktop) },
                        enabled = clientIdInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = CircleShape,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                    ) {
                        Text(
                            text = if (session.loggedIn) "Reauthenticate with Spotify" else "Sign in with Spotify (PKCE)",
                            style = typo().labelLarge,
                        )
                    }

                    if (session.loggedIn) {
                        OutlinedButton(
                            onClick = { viewModel.logoutSpotify() },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) {
                            Text("Disconnect Spotify Session", style = typo().labelLarge)
                        }
                    }
                }

                if (loginState is SpotifyLoginState.AwaitingApproval || loginState is SpotifyLoginState.Failed) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text =
                            if (isDesktop) {
                                "Listening on $redirectUri — if your browser did not redirect automatically, paste the final URL below:"
                            } else {
                                "If the browser did not return automatically, paste the callback redirect URL below:"
                            },
                        style = typo().bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = callbackInput,
                        onValueChange = { callbackInput = it },
                        label = { Text("Callback URL (code & state)") },
                        singleLine = true,
                        textStyle = typo().bodySmall,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = { viewModel.completeSpotifyLoginFromCallback(callbackInput) },
                        enabled = callbackInput.isNotBlank() && !busy,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = CircleShape,
                    ) {
                        Text("Complete Sign-In", style = typo().labelMedium)
                    }
                }

                // Feature & Limitation Honesty Matrix
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Official API Feature Support",
                        style = typo().labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    capabilities.forEach { cap ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = if (cap.supported) SimpIcons.Check else SimpIcons.Close,
                                contentDescription = null,
                                tint = if (cap.supported) Color(0xFF22C55E) else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp).padding(top = 2.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cap.feature,
                                    style = typo().bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = cap.note,
                                    style = typo().bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(innerPadding.calculateBottomPadding() + 48.dp))
        }

        VerticalScrollBar(
            scrollState = scrollState,
            modifier = Modifier.padding(bottom = DesktopMiniPlayerClearance),
        )

        TopAppBar(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .hazeBlur(HazeInput.Sources(hazeState), ultraThinBarStyle()),
            title = {
                Text(
                    text = stringResource(Res.string.log_in_to_spotify),
                    style = typo().titleMedium,
                )
            },
            navigationIcon = {
                Box(Modifier.padding(horizontal = 5.dp)) {
                    RippleIconButton(
                        SimpIcons.ArrowBackIosNew,
                        Modifier.size(32.dp),
                        true,
                        tint = MaterialTheme.colorScheme.onSurface,
                    ) {
                        navController.navigateUp()
                    }
                }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
        )
    }
}
