package com.kuyermqi.quotawidget.mistral

import com.kuyermqi.quotawidget.domain.QuotaWindowKind
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MistralBillingClientTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun toWindows_prefersApiBudgetAsMonthlyWindow() {
        val envelope = MistralBudgetEnvelope(
            apiBudget = MistralBudgetDto(
                usagePercentage = 42.5,
                initialBudget = 25.5,
                currency = "EUR",
                resetAt = "2026-12-01T00:00:00Z",
                paygEnabled = true,
            ),
            vibeBudget = MistralBudgetDto(usagePercentage = 10.0),
        )

        val windows = MistralBillingClient.toWindows(envelope, NOW)

        assertEquals(1, windows.size)
        assertEquals(QuotaWindowKind.MONTHLY, windows[0].kind)
        assertEquals(42.5, windows[0].usedPercent)
        assertEquals((RESET_AT_EPOCH_MS - NOW) / 1_000L, windows[0].resetInSec)
    }

    @Test
    fun toWindows_fallsBackToVibeBudgetForChatPlanKeys() {
        val envelope = MistralBudgetEnvelope(
            vibeBudget = MistralBudgetDto(usagePercentage = 7.0),
        )

        val window = MistralBillingClient.toWindows(envelope, NOW).single()

        assertEquals(QuotaWindowKind.MONTHLY, window.kind)
        assertEquals(7.0, window.usedPercent)
        assertNull(window.resetInSec)
    }

    @Test
    fun toWindows_isEmptyWhenNoBudgetCarriesAPercentage() {
        assertTrue(
            MistralBillingClient.toWindows(MistralBudgetEnvelope(), NOW).isEmpty(),
        )
        assertTrue(
            MistralBillingClient.toWindows(
                MistralBudgetEnvelope(apiBudget = MistralBudgetDto()),
                NOW,
            ).isEmpty(),
        )
    }

    @Test
    fun toWindows_clampsOutOfRangePercentage() {
        val envelope = MistralBudgetEnvelope(
            apiBudget = MistralBudgetDto(usagePercentage = 140.0),
        )

        assertEquals(100.0, MistralBillingClient.toWindows(envelope, NOW).single().usedPercent)
    }

    @Test
    fun resetInSeconds_clampsPastAndIgnoresMissing() {
        assertNull(MistralBillingClient.resetInSeconds(null, NOW))
        assertNull(MistralBillingClient.resetInSeconds("not-a-date", NOW))
        assertEquals(0L, MistralBillingClient.resetInSeconds("2020-01-01T00:00:00Z", NOW))
        assertEquals(120L, MistralBillingClient.resetInSeconds("2026-11-08T12:02:00Z", NOW))
    }

    @Test
    fun decode_budgetEnvelopeFromApiPayload() {
        val payload = """
            {
              "api_budget": {
                "usage_percentage": 0.4193314,
                "initial_budget": 8.5,
                "currency": "EUR",
                "reset_at": "2026-12-01T00:00:00+00:00",
                "payg_enabled": false
              },
              "vibe_budget": {
                "usage_percentage": 12.0,
                "initial_budget": 10.0,
                "currency": "EUR",
                "reset_at": "2026-12-01T00:00:00Z",
                "payg_enabled": true
              }
            }
        """.trimIndent()

        val envelope = json.decodeFromString(MistralBudgetEnvelope.serializer(), payload)
        val window = MistralBillingClient.toWindows(envelope, NOW).single()

        assertEquals(0.4193314, window.usedPercent)
        assertEquals((RESET_AT_EPOCH_MS - NOW) / 1_000L, window.resetInSec)
    }

    @Test
    fun parseIso8601_knownEpochs() {
        assertEquals(0L, parseIso8601EpochMs("1970-01-01T00:00:00Z"))
        assertEquals(946_684_800_000L, parseIso8601EpochMs("2000-01-01T00:00:00Z"))
        assertEquals(RESET_AT_EPOCH_MS, parseIso8601EpochMs("2026-12-01T00:00:00Z"))
        assertEquals(RESET_AT_EPOCH_MS, parseIso8601EpochMs("2026-12-01T00:00:00+00:00"))
        assertEquals(RESET_AT_EPOCH_MS, parseIso8601EpochMs("2026-12-01T01:00:00+01:00"))
        assertEquals(RESET_AT_EPOCH_MS - 5L * 3_600_000L, parseIso8601EpochMs("2026-11-30T19:00:00-05:00"))
        assertEquals(RESET_AT_EPOCH_MS + 500L, parseIso8601EpochMs("2026-12-01T00:00:00.500Z"))
        assertEquals(RESET_AT_EPOCH_MS, parseIso8601EpochMs("2026-12-01 00:00:00Z"))
    }

    @Test
    fun parseIso8601_rejectsMalformedInput() {
        assertNull(parseIso8601EpochMs(null))
        assertNull(parseIso8601EpochMs(""))
        assertNull(parseIso8601EpochMs("2026-13-01T00:00:00Z"))
        assertNull(parseIso8601EpochMs("2026-12-01T25:00:00Z"))
        assertNull(parseIso8601EpochMs("2026-12-01"))
        assertNull(parseIso8601EpochMs("2026-12-01T00:00:00+99:00"))
    }

    @Test
    fun daysFromCivil_matchesUnixEpochBoundaries() {
        assertEquals(0L, daysFromCivil(1970, 1, 1))
        assertEquals(365L, daysFromCivil(1971, 1, 1))
        assertEquals(10_957L, daysFromCivil(2000, 1, 1))
    }

    private companion object {
        const val NOW = 1_794_139_200_000L // 2026-11-08T12:00:00Z
        val RESET_AT_EPOCH_MS = parseIso8601EpochMs("2026-12-01T00:00:00Z")!!
    }
}
