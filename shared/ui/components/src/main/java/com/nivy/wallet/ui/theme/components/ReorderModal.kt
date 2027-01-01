package com.nivy.wallet.ui.theme.components

import android.content.Context
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.core.view.ViewCompat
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
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogOpening
import com.nivy.wallet.ui.theme.modal.retainState

/**
 * The dialog that puts a page's [initialItems] in another order, each by its [name], in its [color],
 * moved by its handle. Done tells [onReordered] the order the list shows, if a row was moved.
 */
@Suppress("ParameterNaming")
@Composable
fun <T> BoxScope.ReorderModal(
    visible: Boolean,
    initialItems: List<T>,
    dismiss: () -> Unit,
    onReordered: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    color: @Composable (T) -> Color = { MaterialTheme.colorScheme.onSurface },
    name: @Composable (T) -> String,
) {
    // The order the list shows once a row has moved, for Done to save. The page may load its items
    // again meanwhile: the list doesn't show those, so they don't change it. Each opening starts from
    // the current list: an earlier one's order must not be sent again.
    var reordered: List<T>? by retainState(dialogOpening(visible)) { null }

    NivyModal(
        modifier = modifier,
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
                reordered?.let(onReordered)
                dismiss()
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))

        ModalTitle(text = stringResource(R.string.reorder))

        Spacer(Modifier.height(24.dp))

        val colorMedium = MaterialTheme.colorScheme.surfaceVariant
        val haptics = LocalHapticFeedback.current
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = {
                SheetRows(it).apply {
                    val itemTouchHelper = itemTouchHelper(colorMedium, haptics)
                    adapter = Adapter(reordered ?: initialItems, itemTouchHelper, name, color) { items ->
                        reordered = items
                    }
                    layoutManager = LinearLayoutManager(it)
                    itemTouchHelper.attachToRecyclerView(this)
                }
            },
        )
    }
}

// The rows. Pulled down from their top, they bring the sheet with them, as every sheet's do.
private class SheetRows(context: Context) : RecyclerView(context) {
    // From where the finger is on the screen to where it is on the list, when it went down.
    private var toList = 0f
    private var flung = false

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            // A finger down on the list is the list's until it's up. The sheet, which is dragged from
            // anywhere, would take one that goes up where the list has ended, and come down with it on
            // its way back.
            parent.requestDisallowInterceptTouchEvent(true)
            toList = e.y - e.rawY
        }
        // Where it would be had the list stayed where it was: the list goes down under the finger with
        // the sheet, and would take each step for half of it, trembling when it rests.
        val down = e.rawY + toList - e.y
        e.offsetLocation(0f, down)
        return super.dispatchTouchEvent(e).also { e.offsetLocation(0f, -down) }
    }

    override fun dispatchNestedPreFling(velocityX: Float, velocityY: Float): Boolean {
        flung = true
        return super.dispatchNestedPreFling(velocityX, velocityY)
    }

    // The sheet is let go by a fling, and a finger that rests before it lifts flings nothing.
    override fun stopNestedScroll(type: Int) {
        if (type == ViewCompat.TYPE_TOUCH && !flung) super.dispatchNestedPreFling(0f, 0f)
        flung = false
        super.stopNestedScroll(type)
    }
}

private class Adapter<T>(
    items: List<T>,
    private val itemTouchHelper: ItemTouchHelper,
    private val name: @Composable (T) -> String,
    private val color: @Composable (T) -> Color,
    private val onReorder: (List<T>) -> Unit,
) : RecyclerView.Adapter<Adapter<T>.ItemViewHolder>() {
    private val items = items.toMutableList()

    // Past every row between, as a fast finger passes several at once.
    fun moveItem(from: Int, to: Int) {
        items.add(to, items.removeAt(from))
        notifyItemMoved(from, to)
        onReorder(items.toList())
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ItemViewHolder(ComposeView(parent.context))

    override fun onBindViewHolder(holder: ItemViewHolder, position: Int) = holder.display(items[position])

    override fun getItemCount() = items.size

    inner class ItemViewHolder(private val view: ComposeView) : RecyclerView.ViewHolder(view) {

        fun display(item: T) {
            view.setContent {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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

                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 24.dp)
                            .padding(vertical = 8.dp),
                        text = name(item),
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = color(item),
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

private fun itemTouchHelper(colorMedium: Color, haptics: HapticFeedback): ItemTouchHelper {
    val simpleItemTouchCallback = object : ItemTouchHelper.SimpleCallback(UP or DOWN, 0) {
        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder
        ): Boolean {
            (recyclerView.adapter as Adapter<*>)
                .moveItem(from = viewHolder.bindingAdapterPosition, to = target.bindingAdapterPosition)
            haptics.stopPassed()

            return true
        }

        // No direction to swipe in is given.
        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

        // Called with the row that's picked up, which is filled, and with none once it's let go.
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
