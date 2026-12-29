package app.takeyourmeds.ui.today

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.takeyourmeds.R
import app.takeyourmeds.data.DoseAnswer
import app.takeyourmeds.data.DoseState
import app.takeyourmeds.theme.Spacing
import app.takeyourmeds.ui.appViewModelExtras
import app.takeyourmeds.ui.common.BannerTone
import app.takeyourmeds.ui.common.EmptyState
import app.takeyourmeds.ui.common.WarningBanner
import app.takeyourmeds.ui.common.rememberTimeFormatter
import app.takeyourmeds.work.openAppNotificationSettings
import app.takeyourmeds.work.openBackgroundRestrictionSettings
import app.takeyourmeds.work.openChannelNotificationSettings
import app.takeyourmeds.work.openExactAlarmSettings
import app.takeyourmeds.work.readGrants
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    onOpenSupport: () -> Unit,
    onOpenSetup: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TodayViewModel = viewModel(factory = TodayViewModel.Factory, extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reread(context.readGrants()) }
    val snackbar = remember { SnackbarHostState() }
    val list = rememberLazyListState()
    val markedTaken = stringResource(R.string.dose_marked_taken)
    val markedSkipped = stringResource(R.string.dose_marked_skipped)
    val undo = stringResource(R.string.dose_undo)

    LaunchedEffect(viewModel) {
        viewModel.undoOffers.collectLatest { (key, answer) ->
            val marked =
                when (answer) {
                    DoseAnswer.Taken -> markedTaken
                    DoseAnswer.Skipped -> markedSkipped
                }
            when (snackbar.showSnackbar(marked, actionLabel = undo, duration = SnackbarDuration.Long)) {
                SnackbarResult.ActionPerformed -> viewModel.undo(key)
                SnackbarResult.Dismissed -> viewModel.undoExpired(key)
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_today)) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { insets ->
        when {
            state.loading -> Unit

            state.nothingToShow ->
                EmptyState(message = stringResource(state.empty.message), modifier = Modifier.padding(insets))

            else -> {
                HoldAtTop(list, content = state)
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize().padding(insets),
                    contentPadding = PaddingValues(horizontal = Spacing.base, vertical = Spacing.tight),
                ) {
                    if (state.blocked) {
                        item(key = "blocked") {
                            WarningBanner(
                                title = stringResource(R.string.today_blocked_title),
                                body = stringResource(R.string.today_blocked_body),
                                actionLabel = stringResource(R.string.today_blocked_action),
                                onAct = {
                                    val channel = state.blockedChannel
                                    if (channel == null) {
                                        context.openAppNotificationSettings()
                                    } else {
                                        context.openChannelNotificationSettings(channel)
                                    }
                                },
                                modifier = Modifier.padding(top = Spacing.tight),
                            )
                        }
                    }
                    if (state.restricted) {
                        item(key = "restricted") {
                            WarningBanner(
                                title = stringResource(R.string.today_restricted_title),
                                body = stringResource(R.string.today_restricted_body),
                                actionLabel = stringResource(R.string.today_restricted_action),
                                onAct = { context.openBackgroundRestrictionSettings() },
                                modifier = Modifier.padding(top = Spacing.tight),
                            )
                        }
                    }
                    if (state.late) {
                        item(key = "late") {
                            WarningBanner(
                                title = stringResource(R.string.today_late_title),
                                body = stringResource(R.string.today_late_body_long),
                                actionLabel = stringResource(R.string.today_late_action),
                                onAct = { context.openExactAlarmSettings() },
                                modifier = Modifier.padding(top = Spacing.tight),
                                tone = BannerTone.Tertiary,
                            )
                        }
                    }
                    if (state.showSetupCard) {
                        item(key = "setup") {
                            SetupCard(
                                onOpen = {
                                    viewModel.answerSetupAsk()
                                    onOpenSetup()
                                },
                                onDecline = viewModel::answerSetupAsk,
                            )
                        }
                    }
                    if (state.showTipAsk) {
                        item(key = "tip-ask") {
                            TipAskCard(
                                onTip = {
                                    viewModel.answerTipAsk()
                                    onOpenSupport()
                                },
                                onDecline = viewModel::answerTipAsk,
                            )
                        }
                    }
                    if (state.groups.isEmpty()) {
                        item(key = "empty") { EmptyState(stringResource(state.empty.message)) }
                    }
                    for (group in state.groups) {
                        item(key = "time-${group.at}") { TimeHeader(group) }
                        items(group.doses, key = { it.key.tag }) { dose ->
                            DoseCard(dose, onAnswer = { answer -> viewModel.answer(dose.key, answer) })
                        }
                    }
                }
            }
        }
    }
}

private val TodayEmpty.message: Int
    @StringRes get() =
        when (this) {
            TodayEmpty.NoTimes -> R.string.today_empty
            TodayEmpty.NoneLeftToday -> R.string.today_none_left
        }

@Composable
private fun TimeHeader(group: TimeGroup) {
    val format = rememberTimeFormatter()
    Text(
        text =
            format(group.at.toLocalTime()).let { time ->
                if (group.isYesterday) stringResource(R.string.today_header_yesterday, time) else time
            },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .padding(top = Spacing.base, bottom = Spacing.tight)
                .semantics { heading() },
    )
}

@Composable
private fun DoseCard(
    dose: DoseRow,
    onAnswer: (DoseAnswer) -> Unit,
) {
    val modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.tight)
    when (dose.state) {
        DoseState.Due ->
            Card(modifier = modifier) {
                DoseContent(dose, actions = { AnswerActions(onAnswer, favourTaken = true) }) {
                    Text(
                        text = stringResource(R.string.dose_due),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    dose.snoozedUntil?.let { until ->
                        val format = rememberTimeFormatter()
                        Text(
                            text = stringResource(R.string.dose_snoozed_until, format(until)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

        DoseState.Missed ->
            OutlinedCard(modifier = modifier) {
                DoseContent(dose, actions = { AnswerActions(onAnswer, favourTaken = false) }) {
                    Text(
                        text = stringResource(R.string.dose_missed),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

        DoseState.Taken ->
            OutlinedCard(modifier = modifier) {
                DoseContent(dose) {
                    val format = rememberTimeFormatter()
                    AnswerLine(
                        icon = rememberVectorPainter(Icons.Filled.CheckCircle),
                        tint = MaterialTheme.colorScheme.primary,
                        text = stringResource(R.string.dose_taken_at, dose.takenAt?.let(format).orEmpty()),
                    )
                }
            }

        DoseState.Skipped ->
            OutlinedCard(modifier = modifier) {
                DoseContent(dose) {
                    AnswerLine(
                        icon = painterResource(R.drawable.ic_dose_skipped),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = stringResource(R.string.dose_skipped),
                    )
                }
            }

        DoseState.Upcoming -> OutlinedCard(modifier = modifier) { DoseContent(dose) {} }
    }
}

/** A tonal *Mark as taken* hours late would read as a prompt to take it now, so a Missed Dose favours neither. */
@Composable
private fun AnswerActions(
    onAnswer: (DoseAnswer) -> Unit,
    favourTaken: Boolean,
) {
    val buttonHeight = Modifier.heightIn(min = LocalMinimumInteractiveComponentSize.current)
    FlowRow(
        modifier = Modifier.fillMaxWidth().semantics { isTraversalGroup = true },
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight, Alignment.End),
    ) {
        TextButton(onClick = { onAnswer(DoseAnswer.Skipped) }, modifier = buttonHeight) {
            Text(stringResource(R.string.dose_skip))
        }
        // Drawn last, so in a narrow row Skip wraps above it, but read first.
        val onTaken = { onAnswer(DoseAnswer.Taken) }
        val takenModifier = buttonHeight.semantics { traversalIndex = -1f }
        if (favourTaken) {
            FilledTonalButton(onClick = onTaken, modifier = takenModifier) {
                Text(stringResource(R.string.dose_mark_taken))
            }
        } else {
            TextButton(onClick = onTaken, modifier = takenModifier) {
                Text(stringResource(R.string.dose_mark_taken))
            }
        }
    }
}

@Composable
private fun AnswerLine(
    icon: Painter,
    tint: Color,
    text: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun DoseContent(
    dose: DoseRow,
    actions: @Composable () -> Unit = {},
    state: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(Spacing.base),
        verticalArrangement = Arrangement.spacedBy(Spacing.hair),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(Spacing.hair),
        ) {
            Text(dose.name, style = MaterialTheme.typography.titleMedium)
            Text(
                text = dose.amount,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state()
        }
        actions()
    }
}
