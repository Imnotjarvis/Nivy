package com.nivy.widget.transaction

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.state.GlanceStateDefinition
import com.nivy.base.model.TransactionType
import com.nivy.domain.AppStarter
import com.nivy.widget.look.AddButton
import com.nivy.widget.look.AddFill
import com.nivy.widget.look.WidgetAdd
import com.nivy.widget.look.WidgetLook
import com.nivy.widget.look.WidgetLookSettings
import com.nivy.widget.look.adds
import com.nivy.widget.look.paddingBySide
import com.nivy.widget.look.rememberWidgetRuler
import com.nivy.widget.look.surface
import com.nivy.widget.look.widgetNeeds
import kotlinx.coroutines.flow.first

/** A widget of three buttons that open a new expense, income or transfer, in the app's own look. */
class AddWidget(
    private val getAppStarter: (Context) -> AppStarter = { it.widgetNeeds().appStarter() },
    private val getLookSettings: (Context) -> WidgetLookSettings = { it.widgetNeeds().lookSettings() },
) : GlanceAppWidget() {
    // What its buttons show depends on how large they are: it's drawn for each size the launcher gives it.
    override val sizeMode = SizeMode.Exact

    // It keeps nothing: how it looks is in the settings.
    override val stateDefinition: GlanceStateDefinition<*>? = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appStarter = getAppStarter(context)
        val settings = getLookSettings(context)
        val first = settings.look.first()
        provideContent {
            val look by settings.look.collectAsState(first)
            AddWidgetContent(look) { type ->
                // An activity's action: a tap opens the app itself, not through a broadcast receiver.
                actionStartActivity(appStarter.addTransactionIntent(type))
            }
        }
    }
}

/** The widget in [look], each of its thirds with the tap that [onAdd] gives for what it adds. */
@Composable
internal fun AddWidgetContent(look: WidgetLook, onAdd: (TransactionType) -> Action) {
    val context = LocalContext.current
    val colors = look.colors()
    val corners = look.corners(LocalSize.current)
    val thirds = addThirds(
        corners = corners,
        ruler = rememberWidgetRuler(),
        pixelsPerDp = context.resources.displayMetrics.density,
        word = { context.getString(it.word) },
    )
    Row(GlanceModifier.fillMaxSize().surface(corners, colors.surface)) {
        thirds.forEach { third ->
            Box(
                GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .paddingBySide(third.start, third.inset, third.end, third.inset)
                    .adds(third.add, context, onAdd(third.add.type), showsPress = false),
            ) {
                AddButton(
                    add = third.add,
                    form = third.form,
                    fill = if (third.add == WidgetAdd.EXPENSE) AddFill.Accent else AddFill.Panel,
                    colors = colors,
                    corners = corners,
                    modifier = GlanceModifier.fillMaxSize(),
                    showsPress = true,
                )
            }
        }
    }
}
