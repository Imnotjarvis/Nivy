package com.nivy.simulator

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.ChoiceRow
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.ModalNameInput
import com.nivy.wallet.ui.theme.modal.ModalPositiveButton
import com.nivy.wallet.ui.theme.modal.ModalSave
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import java.util.UUID

/** The simulations to choose from, the dialog that names one, and the one that deletes it. */
@Composable
internal fun BoxWithConstraintsScope.SimulationDialogs(state: SimulatorState, onEvent: (SimulatorEvent) -> Unit) {
    val dismiss = { onEvent(SimulatorEvent.Dismiss) }

    NivyModal(
        id = ChooseId,
        visible = state.choosing,
        dismiss = dismiss,
        primaryAction = {
            ModalPositiveButton(
                modifier = Modifier.testTag("simulator_new_simulation"),
                text = stringResource(R.string.simulator_new),
                iconStart = R.drawable.ic_plus,
            ) { onEvent(SimulatorEvent.New) }
        },
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(stringResource(R.string.simulator_simulations))
        Spacer(Modifier.height(16.dp))
        // As in every list to choose from: the one shown filled with the accent, with a tick; the
        // others outlined, their names in the text's color.
        state.simulations.forEach { simulation ->
            ChoiceRow(text = simulation.name.value, chosen = simulation.id == state.simulation?.id) {
                onEvent(SimulatorEvent.Show(simulation.id))
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    // Opened with a new id each time, so its field starts from the name it's given.
    val naming = dialogData(state.naming)
    val namingId = remember(naming) { UUID.randomUUID() }
    var name by remember(naming) {
        val current = naming?.simulation?.name?.value.orEmpty()
        mutableStateOf(TextFieldValue(current, selection = TextRange(current.length)))
    }
    NivyModal(
        id = namingId,
        visible = state.naming != null,
        dismiss = dismiss,
        primaryAction = {
            ModalSave(
                modifier = Modifier.testTag("simulator_save_name"),
                enabled = name.text.isNotBlank(),
            ) { onEvent(SimulatorEvent.SaveName(name.text)) }
        },
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(
            stringResource(if (naming?.simulation == null) R.string.simulator_new else R.string.simulator_rename_title)
        )
        Spacer(Modifier.height(24.dp))
        ModalNameInput(
            hint = stringResource(R.string.simulator_name_hint),
            autoFocusKeyboard = naming?.autoFocusKeyboard ?: true,
            textFieldValue = name,
            setTextFieldValue = { name = it },
        )
        Spacer(Modifier.height(24.dp))
    }

    DeleteModal(
        title = stringResource(R.string.confirm_deletion),
        description = stringResource(R.string.simulator_delete_description, state.simulation?.name?.value.orEmpty()),
        visible = state.deleting,
        dismiss = dismiss,
        onDelete = { onEvent(SimulatorEvent.ConfirmDelete) },
    )
}

private val ChooseId: UUID = UUID.nameUUIDFromBytes("simulator_simulations".toByteArray())
