package com.nivy.wallet.ui.theme.components

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_DRAG
import androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_IDLE
import androidx.recyclerview.widget.ItemTouchHelper.DOWN
import androidx.recyclerview.widget.ItemTouchHelper.UP
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.haptics.letGo
import com.nivy.design.system.haptics.pickedUp
import com.nivy.design.system.haptics.stopPassed
import com.nivy.ui.R
import com.nivy.wallet.domain.data.Reorderable
import com.nivy.wallet.ui.theme.modal.NivyModal
import java.util.UUID

/**
 * The dialog that puts a page's [initialItems] in another order, each row moved by its handle. Done tells
 * [onReordered] the order the list shows, each item numbered by its place, if a row was moved.
 */
@Suppress("UNCHECKED_CAST", "ParameterNaming")
@Composable
fun <T : Reorderable> BoxScope.ReorderModalSingleType(
    visible: Boolean,
    initialItems: List<T>,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    id: UUID = UUID.randomUUID(),
    titleContent: @Composable ColumnScope.() -> Unit = {
        Text(
            modifier = Modifier.padding(start = 24.dp),
            text = stringResource(R.string.reorder),
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )
    },
    onReordered: ((List<T>) -> Unit)? = null,
    itemContent: @Composable (Int, T) -> Unit
) {
    ReorderModal<T>(
        modifier = modifier,
        visible = visible,
        id = id,
        initialItems = initialItems,
        titleContent = titleContent,
        dismiss = dismiss,
        onReordered = { listAny ->
            val shown = listAny as? List<T> ?: error("List<T> cast exception.")
            onReordered?.invoke(shown.mapIndexed { place, item -> item.withNewOrderNum(place.toDouble()) as T })
        },
        itemContent = { index, itemAny ->
            itemContent(index, itemAny as T)
        }
    )
}

@Suppress("ParameterNaming")
@Composable
private fun <T : Reorderable> BoxScope.ReorderModal(
    visible: Boolean,
    initialItems: List<Any>,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    id: UUID = UUID.randomUUID(),
    titleContent: @Composable ColumnScope.() -> Unit = {
        Text(
            modifier = Modifier.padding(start = 24.dp),
            text = stringResource(R.string.reorder),
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )
    },
    onReordered: ((List<Any>) -> Unit)? = null,
    itemContent: @Composable RowScope.(Int, Any) -> Unit
) {
    // The order the list shows once a row has moved, for Done to save. The page may load its items
    // again meanwhile: the list doesn't show those, so they don't change it.
    var reordered by remember { mutableStateOf<List<Any>?>(null) }
    // Each opening starts from the current list: an earlier one's order must not be sent again.
    LaunchedEffect(visible) { reordered = null }

    NivyModal(
        modifier = modifier,
        id = id,
        visible = visible,
        scrollState = null,
        dismiss = dismiss,
        primaryAction = {
            NivyCircleButton(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("reorder_done"),
                backgroundColor = Nivy,
                icon = R.drawable.ic_check,
                tint = White
            ) {
                reordered?.let { onReordered?.invoke(it) }
                dismiss()
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))

        titleContent()

        Spacer(Modifier.height(24.dp))

        val colorMedium = MaterialTheme.colorScheme.surfaceVariant
        val haptics = LocalHapticFeedback.current
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = {
                RecyclerView(it).apply {
                    val itemTouchHelper = itemTouchHelper<T>(
                        colorMedium = colorMedium,
                        haptics = haptics,
                    )
                    adapter = Adapter<T>(
                        itemTouchHelper = itemTouchHelper,
                        itemContent = itemContent,
                        onReorder = { reordered = it },
                    )
                    layoutManager = LinearLayoutManager(it)
                    itemTouchHelper.attachToRecyclerView(this)

                    adapter<T>().display(initialItems)
                }
            },
            update = {
            }
        )
    }
}

@Suppress("UNCHECKED_CAST")
private class Adapter<T : Reorderable>(
    private val itemTouchHelper: ItemTouchHelper,
    private val itemContent: @Composable RowScope.(Int, Any) -> Unit,
    private val onReorder: (List<Any>) -> Unit,
) : RecyclerView.Adapter<Adapter<T>.ItemViewHolder>() {
    val data = mutableListOf<Any>()

    @SuppressLint("NotifyDataSetChanged")
    fun display(items: List<Any>) {
        data.clear()
        data.addAll(items)
        notifyDataSetChanged()
    }

    // Past every row between, as a fast finger passes several at once.
    fun moveItem(from: Int, to: Int) {
        data.add(to, data.removeAt(from))
        notifyItemMoved(from, to)
        onReorder(data.toList())
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ItemViewHolder {
        return ItemViewHolder(ComposeView(parent.context))
    }

    override fun onBindViewHolder(holder: ItemViewHolder, position: Int) {
        holder.display(
            item = data[position],
            itemContent = itemContent
        )
    }

    override fun getItemCount() = data.size

    inner class ItemViewHolder(
        itemView: View,
    ) : RecyclerView.ViewHolder(itemView) {

        fun display(
            item: Any,
            itemContent: @Composable RowScope.(Int, Any) -> Unit,
        ) {
            (itemView as ComposeView).setContent {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item as? T != null) {
                        Spacer(Modifier.width(24.dp))

                        NivyIcon(
                            modifier = Modifier
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            itemTouchHelper.startDrag(this@ItemViewHolder)
                                        }
                                    )
                                }
                                .testTag("reorder_drag_handle"),
                            icon = R.drawable.ic_drag_handle,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            contentDescription = stringResource(R.string.reorder)
                        )

                        Spacer(Modifier.width(4.dp))
                    }

                    itemContent(bindingAdapterPosition, item)
                }
            }
        }
    }
}

private fun <T : Reorderable> itemTouchHelper(
    colorMedium: Color,
    haptics: HapticFeedback,
): ItemTouchHelper {
    // 1. Note that I am specifying all 4 directions.
    //    Specifying START and END also allows
    //    more organic dragging than just specifying UP and DOWN.
    val simpleItemTouchCallback = object : ItemTouchHelper.SimpleCallback(UP or DOWN, 0) {
        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder
        ): Boolean {
            val adapter = recyclerView.adapter<T>()

            val from = viewHolder.bindingAdapterPosition
            val to = target.bindingAdapterPosition

            if (adapter.data[from] !is Reorderable) return false
            adapter.moveItem(from, to)
            haptics.stopPassed()

            return true
        }

        override fun onSwiped(
            viewHolder: RecyclerView.ViewHolder,
            direction: Int
        ) {
            // 4. Code block for horizontal swipe.
            //    ItemTouchHelper handles horizontal swipe as well, but
            //    it is not relevant with reordering. Ignoring here.
        }

        // 1. This callback is called when a ViewHolder is selected, and with none once it's let go.
        //    We highlight the ViewHolder here.
        override fun onSelectedChanged(
            viewHolder: RecyclerView.ViewHolder?,
            actionState: Int
        ) {
            super.onSelectedChanged(viewHolder, actionState)

            when (actionState) {
                ACTION_STATE_DRAG -> {
                    viewHolder?.itemView?.setBackgroundColor(colorMedium.toArgb())
                    haptics.pickedUp()
                }
                ACTION_STATE_IDLE -> haptics.letGo()
            }
        }

        override fun clearView(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder
        ) {
            super.clearView(recyclerView, viewHolder)
            viewHolder.itemView.background = null
        }
    }
    return ItemTouchHelper(simpleItemTouchCallback)
}

@Suppress("UNCHECKED_CAST")
private fun <T : Reorderable> RecyclerView.adapter() = adapter as? Adapter<T>
    ?: error("Adapter not set or wrong adapter set to recyclerview.")

@Composable
fun ReorderButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    CircleButtonFilled(
        modifier = modifier
            .testTag("reorder_button"),
        icon = R.drawable.ic_reorder,
        contentDescription = stringResource(R.string.reorder),
        onClick = onClick
    )
}
