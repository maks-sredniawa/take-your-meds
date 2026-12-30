package app.takeyourmeds.ui.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.takeyourmeds.R
import app.takeyourmeds.theme.Spacing
import app.takeyourmeds.ui.appViewModelExtras
import app.takeyourmeds.ui.common.DetailScaffold
import app.takeyourmeds.ui.common.LinkRow
import app.takeyourmeds.ui.common.LinkTarget
import app.takeyourmeds.ui.common.SectionHeader
import app.takeyourmeds.work.openAutostartSettings
import app.takeyourmeds.work.openBackgroundRestrictionSettings
import app.takeyourmeds.work.openBatteryOptimisationSettings
import app.takeyourmeds.work.readPhoneLimits

/** The phone settings that can stop the app (`docs/phase-2.md` §5). Leaves once the phone needs neither row. */
@Composable
fun SetupScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SetupViewModel = viewModel(factory = SetupViewModel.Factory, extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val limits = state.limits
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reread(context.readPhoneLimits()) }

    LaunchedEffect(limits.needsSetup) {
        if (!limits.needsSetup) onBack()
    }

    DetailScaffold(title = stringResource(R.string.setup_title), onBack = onBack, modifier = modifier) { inner ->
        Column(modifier = inner.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Spacing.tight)) {
            Paragraph(R.string.setup_intro)

            if (limits.showsAutostart) {
                SectionHeader(stringResource(R.string.setup_autostart_title))
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.snug)) {
                    Paragraph(R.string.setup_autostart_body)
                    Paragraph(R.string.setup_autostart_unknown)
                }
                HandOff(
                    title = R.string.setup_autostart_action,
                    hint = R.string.setup_autostart_action_hint,
                    failed = state.failed == SetupRow.Autostart,
                    onOpen = { viewModel.handedOff(SetupRow.Autostart, context.openAutostartSettings()) },
                )
            }

            if (limits.showsBattery) {
                SectionHeader(stringResource(R.string.setup_battery_title))
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.snug)) {
                    Text(
                        text =
                            stringResource(
                                if (limits.limitedByBattery) {
                                    R.string.setup_battery_state_on
                                } else {
                                    R.string.setup_battery_state_off
                                },
                            ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier =
                            Modifier
                                .padding(horizontal = Spacing.base)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Paragraph(R.string.setup_battery_body)
                }
                HandOff(
                    title = R.string.setup_battery_action,
                    hint =
                        if (limits.backgroundRestricted) {
                            R.string.setup_battery_action_hint_restricted
                        } else {
                            R.string.setup_battery_action_hint
                        },
                    failed = state.failed == SetupRow.Battery,
                    onOpen = {
                        val opened =
                            if (limits.backgroundRestricted) {
                                context.openBackgroundRestrictionSettings()
                            } else {
                                context.openBatteryOptimisationSettings()
                            }
                        viewModel.handedOff(SetupRow.Battery, opened)
                    },
                )
            }
        }
    }
}

@Composable
private fun Paragraph(
    @StringRes text: Int,
) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(horizontal = Spacing.base),
    )
}

@Composable
private fun HandOff(
    @StringRes title: Int,
    @StringRes hint: Int,
    failed: Boolean,
    onOpen: () -> Unit,
) {
    LinkRow(
        title = stringResource(title),
        subtitle = stringResource(hint),
        target = LinkTarget.Outside,
        onClick = onOpen,
        modifier = Modifier.padding(top = Spacing.tight),
    )
    if (failed) {
        Text(
            text = stringResource(R.string.setup_open_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier =
                Modifier
                    .padding(horizontal = Spacing.base, vertical = Spacing.snug)
                    .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
