package app.takeyourmeds.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.takeyourmeds.R
import app.takeyourmeds.theme.Spacing

@Composable
internal fun SetupCard(
    onOpen: () -> Unit,
    onDecline: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.tight)) {
        Column(modifier = Modifier.padding(Spacing.base)) {
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.today_setup_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.hair),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                modifier = Modifier.padding(top = Spacing.tight),
            ) {
                TextButton(onClick = onOpen) { Text(stringResource(R.string.today_setup_action)) }
                TextButton(onClick = onDecline) { Text(stringResource(R.string.ask_not_now)) }
            }
        }
    }
}
