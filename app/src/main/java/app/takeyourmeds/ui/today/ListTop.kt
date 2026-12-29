package app.takeyourmeds.ui.today

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshots.Snapshot

/**
 * A list left at its top stays there when [content] gains a banner or card above the first Dose. By
 * default a keyed list holds its first visible item in place, so the new one lands out of sight above it.
 */
@Composable
internal fun HoldAtTop(
    list: LazyListState,
    content: Any,
) {
    // Compose skips a call whose only changed argument is unused, so `content` has to be read.
    key(content) {
        SideEffect {
            Snapshot.withoutReadObservation {
                if (list.firstVisibleItemIndex == 0 &&
                    list.firstVisibleItemScrollOffset == 0
                ) {
                    list.requestScrollToItem(0)
                }
            }
        }
    }
}
