package com.kuyermqi.quotawidget.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.kuyermqi.quotawidget.platform.PlatformIds
import com.kuyermqi.quotawidget.widget.WidgetGlanceState.toMistralUsageDisplayMode
import com.kuyermqi.quotawidget.widget.WidgetGlanceState.toMistralUsageProgressStyle
import com.kuyermqi.quotawidget.widget.WidgetGlanceState.toMistralUsageResetStyle
import com.kuyermqi.quotawidget.widget.WidgetGlanceState.toMistralUsageWindowKind
import com.kuyermqi.quotawidget.widget.usage.UsagePercentCompactContent
import com.kuyermqi.quotawidget.widget.usage.UsagePercentWidgetContent

class MistralWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        providePlatformGlance(context, id, PlatformIds.MISTRAL) { state, refreshPhase, openApp, platformTitle ->
            val prefs = currentState<Preferences>()
            UsagePercentWidgetContent(
                platformId = PlatformIds.MISTRAL,
                platformTitle = platformTitle,
                state = state,
                refreshPhase = refreshPhase,
                openApp = openApp,
                windowKind = prefs.toMistralUsageWindowKind(),
                usageDisplayMode = prefs.toMistralUsageDisplayMode(),
                usageProgressStyle = prefs.toMistralUsageProgressStyle(),
                usageResetStyle = prefs.toMistralUsageResetStyle(),
            )
        }
    }
}

class MistralCompactWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        providePlatformGlance(context, id, PlatformIds.MISTRAL) { state, refreshPhase, openApp, _ ->
            val prefs = currentState<Preferences>()
            UsagePercentCompactContent(
                platformId = PlatformIds.MISTRAL,
                state = state,
                refreshPhase = refreshPhase,
                openApp = openApp,
                windowKind = prefs.toMistralUsageWindowKind(),
                usageDisplayMode = prefs.toMistralUsageDisplayMode(),
                usageProgressStyle = prefs.toMistralUsageProgressStyle(),
                usageResetStyle = prefs.toMistralUsageResetStyle(),
            )
        }
    }
}

class MistralWidgetReceiver : QuotaGlanceReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MistralWidget()
}

class MistralCompactWidgetReceiver : QuotaGlanceReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MistralCompactWidget()
}
