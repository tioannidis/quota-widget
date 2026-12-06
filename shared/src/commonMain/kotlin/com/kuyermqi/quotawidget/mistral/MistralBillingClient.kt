package com.kuyermqi.quotawidget.mistral

import com.kuyermqi.quotawidget.domain.HttpStatusException
import com.kuyermqi.quotawidget.domain.NeutralUsageLabels
import com.kuyermqi.quotawidget.domain.QuotaSnapshot
import com.kuyermqi.quotawidget.domain.QuotaUnavailableException
import com.kuyermqi.quotawidget.domain.QuotaWindow
import com.kuyermqi.quotawidget.domain.QuotaWindowKind
import com.kuyermqi.quotawidget.domain.SessionExpiredException
import com.kuyermqi.quotawidget.domain.formatUsagePrimaryDisplay
import com.kuyermqi.quotawidget.platform.PlatformIds
import com.kuyermqi.quotawidget.platform.PlatformRegistry
import com.kuyermqi.quotawidget.util.currentTimeMillis
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Mistral subscription (La Plateforme) quota.
 *
 * `GET /v1/billing/budget` on [api.mistral.ai] answers a standard API key and returns the
 * plan's two monthly allowances: `api_budget` (API usage included in Pro / Education / Team)
 * and `vibe_budget` (Vibe Code usage). Each carries `usage_percentage` (0-100),
 * `initial_budget`, `currency`, `reset_at` (ISO-8601) and `payg_enabled`. The endpoint is
 * part of Mistral's public OpenAPI spec and is the same read the official Vibe CLI uses;
 * reading it requires the `see_org_inference_usage` permission on the key.
 *
 * [api.mistral.ai]: https://api.mistral.ai
 */
class MistralBillingClient(
    private val httpClient: HttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    },
) {
    suspend fun fetchQuota(
        apiKey: String,
        nowEpochMs: Long = currentTimeMillis(),
    ): QuotaSnapshot {
        val response = try {
            httpClient.get(BUDGET_URL) {
                header(HttpHeaders.Authorization, "Bearer $apiKey")
                accept(ContentType.Application.Json)
            }
        } catch (e: ResponseException) {
            throw e.toQuotaException()
        }
        return parseSnapshot(response.bodyAsText(), nowEpochMs)
    }

    private fun parseSnapshot(body: String, nowEpochMs: Long): QuotaSnapshot {
        check(body.isNotBlank()) { "Mistral Antwort leer" }
        val envelope = try {
            json.decodeFromString(MistralBudgetEnvelope.serializer(), body)
        } catch (e: SerializationException) {
            error("Mistral Antwort konnte nicht ausgewertet werden: ${e.message}")
        }
        val windows = toWindows(envelope, nowEpochMs)
        if (windows.isEmpty()) {
            throw QuotaUnavailableException(
                "Mistral hat kein anzeigbares monatliches Kontingent zurückgegeben " +
                    "(kein aktives Subscription/API-Budget für diesen Key)",
            )
        }
        return QuotaSnapshot(
            platformId = PlatformIds.MISTRAL,
            platformName = PlatformRegistry.displayName(PlatformIds.MISTRAL),
            windows = windows,
            primaryDisplay = formatUsagePrimaryDisplay(windows, NeutralUsageLabels),
            updatedAtEpochMs = nowEpochMs,
        )
    }

    companion object {
        const val BUDGET_URL = "https://api.mistral.ai/v1/billing/budget"
        private const val MIN_USAGE_PERCENT = 0.0
        private const val MAX_USAGE_PERCENT = 100.0
        private const val MS_PER_SECOND = 1_000L

        /**
         * Maps the plan budgets to a single monthly window: the API allowance is what an
         * API key spends; the Vibe allowance is the fallback for chat-plan keys.
         */
        fun toWindows(
            envelope: MistralBudgetEnvelope,
            nowEpochMs: Long,
        ): List<QuotaWindow> {
            val budget = envelope.apiBudget ?: envelope.vibeBudget
            val usedPercent = budget?.usagePercentage
            return if (budget != null && usedPercent != null) {
                listOf(
                    QuotaWindow(
                        kind = QuotaWindowKind.MONTHLY,
                        usedPercent = usedPercent.coerceIn(MIN_USAGE_PERCENT, MAX_USAGE_PERCENT),
                        resetInSec = resetInSeconds(budget.resetAt, nowEpochMs),
                    ),
                )
            } else {
                emptyList()
            }
        }

        /** `reset_at` is ISO-8601; clamp clock skew to 0. */
        fun resetInSeconds(resetAt: String?, nowEpochMs: Long): Long? {
            val resetEpochMs = parseIso8601EpochMs(resetAt) ?: return null
            return ((resetEpochMs - nowEpochMs) / MS_PER_SECOND).coerceAtLeast(0L)
        }
    }
}

/** Maps an HTTP failure to the shared failure vocabulary of the refresh pipeline. */
private fun ResponseException.toQuotaException(): Exception {
    val status = response.status
    return when (status) {
        HttpStatusCode.Unauthorized,
        HttpStatusCode.Forbidden,
        -> SessionExpiredException(
            "Mistral API Key ungültig, abgelaufen oder ohne Nutzungsberechtigung",
        )
        HttpStatusCode.TooManyRequests -> HttpStatusException(
            statusCode = status.value,
            message = "Mistral Anfragen zu häufig, bitte später erneut versuchen",
            cause = this,
        )
        else -> HttpStatusException(
            statusCode = status.value,
            message = "Mistral Kontingent-Abfrage fehlgeschlagen: $status",
            cause = this,
        )
    }
}

@Serializable
data class MistralBudgetEnvelope(
    @SerialName("api_budget")
    val apiBudget: MistralBudgetDto? = null,
    @SerialName("vibe_budget")
    val vibeBudget: MistralBudgetDto? = null,
)

@Serializable
data class MistralBudgetDto(
    /** Already the used percent (0-100). */
    @SerialName("usage_percentage")
    val usagePercentage: Double? = null,
    @SerialName("initial_budget")
    val initialBudget: Double? = null,
    val currency: String? = null,
    /** ISO-8601 timestamp of the next monthly reset. */
    @SerialName("reset_at")
    val resetAt: String? = null,
    @SerialName("payg_enabled")
    val paygEnabled: Boolean? = null,
)
