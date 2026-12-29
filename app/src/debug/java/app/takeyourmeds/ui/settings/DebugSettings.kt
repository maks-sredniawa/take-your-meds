package app.takeyourmeds.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.takeyourmeds.MainApplication
import app.takeyourmeds.R
import app.takeyourmeds.data.SampleData
import app.takeyourmeds.theme.Spacing
import app.takeyourmeds.ui.common.SectionHeader
import app.takeyourmeds.ui.common.SwitchRow
import app.takeyourmeds.work.pretendAutostartScreen
import app.takeyourmeds.work.pretendsAutostartScreen
import kotlinx.coroutines.launch

/**
 * The developer-only section of Settings. **This file exists only in the debug source set** — see
 * the release half for why that is a source set and not a `BuildConfig.DEBUG` branch.
 *
 * Add things here freely: a sample-data seeder, a "fire the reminder in two minutes" button, a
 * schema-version stamp. None of it reaches a release binary, and none of its strings reach the
 * translation gate.
 */
@Composable
fun DebugSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = context.applicationContext as MainApplication

    SectionHeader(stringResource(R.string.debug_section))
    DebugRow(stringResource(R.string.debug_seed)) {
        scope.launch { SampleData.seed(app.container.medicines) }
    }
    DebugRow(stringResource(R.string.debug_wipe)) {
        scope.launch { SampleData.wipe(app.container.medicines) }
    }
    var pretending by remember { mutableStateOf(context.pretendsAutostartScreen()) }
    SwitchRow(
        title = stringResource(R.string.debug_autostart),
        subtitle = stringResource(R.string.debug_autostart_hint),
        checked = pretending,
        onChange = {
            context.pretendAutostartScreen(it)
            pretending = it
        },
    )
}

@Composable
private fun DebugRow(
    title: String,
    onClick: () -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = Spacing.base, vertical = Spacing.base),
    )
}
