package com.nivy.transaction

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.threading.DispatchersProvider
import com.nivy.domain.features.Features
import com.nivy.wallet.domain.logic.SmartTitleSuggestionsLogic
import com.nivy.wallet.domain.logic.TitleSuggestion
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

// Long enough to skip the letters of a word typed quickly, and too short to be waited for.
private const val TypingPauseMillis = 150L

/** Titles of earlier transactions, with their category, offered under the title as it's typed. */
@Stable
internal class TitleSuggestions(
    private val smartTitleSuggestionsLogic: SmartTitleSuggestionsLogic,
    private val features: Features,
    private val context: Context,
    private val scope: CoroutineScope,
    private val dispatchers: DispatchersProvider,
) {
    private var suggestions by mutableStateOf(persistentListOf<TitleSuggestion>())
    private var job: Job? = null

    /** The suggestions, or none while they're turned off in the settings. */
    @Composable
    fun shown(): ImmutableList<TitleSuggestion> =
        if (features.showTitleSuggestions.asEnabledState()) {
            suggestions
        } else {
            persistentListOf()
        }

    /**
     * Looks them up again, for [title] in the category [categoryId] on the account [accountId], once typing
     * pauses. A lookup can read all of the account's transactions: there's none while they're turned off.
     */
    fun update(title: String?, categoryId: UUID?, accountId: UUID?) {
        // Each keystroke asks again: an older, slower lookup must not overwrite a newer one.
        job?.cancel()
        job = scope.launch {
            delay(TypingPauseMillis)
            if (!features.showTitleSuggestions.isEnabled(context)) return@launch
            suggestions = withContext(dispatchers.io) {
                smartTitleSuggestionsLogic.suggest(
                    title = title,
                    categoryId = categoryId,
                    accountId = accountId
                )
            }.toPersistentList()
        }
    }
}
