package com.maxrave.simpmusic.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.maxrave.simpmusic.ui.icon.BugReport
import com.maxrave.simpmusic.ui.icon.Forum
import com.maxrave.simpmusic.ui.icon.SimpIcons
import com.maxrave.simpmusic.ui.theme.typo
import org.jetbrains.compose.resources.stringResource
import simpmusic.composeapp.generated.resources.Res
import simpmusic.composeapp.generated.resources.help_and_feedback
import simpmusic.composeapp.generated.resources.help_report_bug
import simpmusic.composeapp.generated.resources.help_report_bug_description

/** Where users get help: the PRVN Music Help & feedback sheet and the top group of Settings. */
object HelpLinks {
    const val GITHUB_REPO = "https://github.com/pritam-79/PRVN-Music"
    const val GITHUB_ISSUES = "https://github.com/pritam-79/PRVN-Music/issues"
    const val GITHUB_RELEASES = "https://github.com/pritam-79/PRVN-Music/releases"
}

/** Help & feedback from the Home avatar menu, shaped like the Create sheet. Each row opens its link. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpFeedbackSheet(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    fun open(url: String) {
        onDismiss()
        uriHandler.openUri(url)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        contentColor = Color.Transparent,
        dragHandle = null,
        scrimColor = Color.Black.copy(alpha = .5f),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        SheetSurface(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(bottom = 8.dp)) {
                SheetHandle()
                Text(
                    text = stringResource(Res.string.help_and_feedback),
                    style = typo().titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                CreateRow(
                    icon = SimpIcons.BugReport,
                    title = stringResource(Res.string.help_report_bug),
                    subtitle = stringResource(Res.string.help_report_bug_description),
                    onClick = { open(HelpLinks.GITHUB_ISSUES) },
                )
                CreateRow(
                    icon = SimpIcons.Forum,
                    title = "PRVN Music GitHub",
                    subtitle = "Source code, releases, and feedback",
                    onClick = { open(HelpLinks.GITHUB_REPO) },
                )
                EndOfModalBottomSheet()
            }
        }
    }
}
