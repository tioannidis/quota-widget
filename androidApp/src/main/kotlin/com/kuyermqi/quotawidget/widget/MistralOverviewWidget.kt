package com.kuyermqi.quotawidget.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.kuyermqi.quotawidget.domain.WidgetDisplayState
import com.kuyermqi.quotawidget.domain.presentUsageOverviewWindowKinds
import com.kuyermqi.quotawidget.platform.PlatformIds
import com.kuyermqi.quotawidget.widget.WidgetGlanceState.toMistralUsageDisplayMode
import com.kuyermqi.quotawidget.widget.WidgetGlanceState.toMistralUsageProgressStyle
import com.kuyermqi.quotawidget.widget.WidgetGlanceState.toMistralUsageResetStyle
import com.kuyermqi.quotawidget.widget.usage.UsageOverviewSizeComfortable
import com.kuyermqi.quotawidget.widget.usage.UsageOverviewSizeCompact
import com.kuyermqi.quotawidget.widget.usage.UsageOverviewWidgetContent

/**
 * Mistral subscription overview: the monthly API budget window.
 */
class MistralOverviewWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SizeCompact, SizeComfortable),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        providePlatformGlance(context, id, PlatformIds.MISTRAL) { state, refreshPhase, openApp, platformTitle ->
            val overviewKinds = when (state) {
                is WidgetDisplayState.Success ->
                    presentUsageOverviewWindowKinds(state.snapshot.windows)
                else -> emptyList()
            }
            val prefs = currentState<Preferences>()
            UsageOverviewWidgetContent(
                platformId = PlatformIds.MISTRAL,
                platformTitle = platformTitle,
                state = state,
                refreshPhase = refreshPhase,
                openApp = openApp,
                usageDisplayMode = prefs.toMistralUsageDisplayMode(),
                usageProgressStyle = prefs.toMistralUsageProgressStyle(),
                usageResetStyle = prefs.toMistralUsageResetStyle(),
                overviewKinds = overviewKinds,
            )
        }
    }

    companion object {
        val SizeCompact: DpSize = UsageOverviewSizeCompact
        val SizeComfortable: DpSize = UsageOverviewSizeComfortable
    }
}

class MistralOverviewWidgetReceiver : QuotaGlanceReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MistralOverviewWidget()
}
