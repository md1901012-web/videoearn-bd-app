package com.example

import com.example.data.model.EarningsLedgerEntry
import com.example.data.model.LedgerPool
import com.example.data.model.SeparatedEarningsSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class EarningsLedgerTest {

    @Test
    fun defaultSummaryStartsAtZeroWithPendingSetup() {
        val summary = SeparatedEarningsSummary()

        assertEquals(0L, summary.viewerNonCashPoints)
        assertEquals(0L, summary.creatorAvailablePaisa)
        assertEquals(0L, summary.creatorPendingPaisa)
        assertEquals(0.0, summary.creatorAvailableBdt, 0.0001)
        assertEquals(0.0, summary.creatorPendingBdt, 0.0001)
        assertEquals("PENDING_SETUP", summary.creatorMode)

        assertEquals(0L, summary.ownerVerifiedRevenuePaisa)
        assertEquals(0L, summary.ownerCreatorPoolPaisa)
        assertEquals(0L, summary.ownerNetPaisa)
        assertEquals(0.0, summary.ownerVerifiedRevenueBdt, 0.0001)
        assertEquals(0.0, summary.ownerCreatorPoolBdt, 0.0001)
        assertEquals(0.0, summary.ownerNetBdt, 0.0001)
        assertEquals("PENDING_SETUP", summary.ownerMode)
    }

    @Test
    fun paisaToBdtConversionIsExactAndReconciles() {
        val summary = SeparatedEarningsSummary(
            creatorAvailablePaisa = 12550L,
            creatorPendingPaisa = 2500L,
            creatorMode = "LIVE",
            ownerVerifiedRevenuePaisa = 50000L,
            ownerCreatorPoolPaisa = 12550L,
            ownerNetPaisa = 37450L,
            ownerMode = "LIVE"
        )

        assertEquals(125.50, summary.creatorAvailableBdt, 0.0001)
        assertEquals(25.00, summary.creatorPendingBdt, 0.0001)
        assertEquals(500.00, summary.ownerVerifiedRevenueBdt, 0.0001)
        assertEquals(125.50, summary.ownerCreatorPoolBdt, 0.0001)
        assertEquals(374.50, summary.ownerNetBdt, 0.0001)
        assertEquals(
            summary.ownerVerifiedRevenuePaisa,
            summary.ownerCreatorPoolPaisa + summary.ownerNetPaisa
        )
    }

    @Test
    fun ledgerPoolsMatchBackendKeysAndViewerEntryIsNonCash() {
        assertEquals("VIEWER_NON_CASH", LedgerPool.VIEWER_NON_CASH.key)
        assertEquals("CREATOR_BDT", LedgerPool.CREATOR_BDT.key)
        assertEquals("OWNER_BDT", LedgerPool.OWNER_BDT.key)

        val viewerEntry = EarningsLedgerEntry(
            txId = "VW-20261230-ABC123",
            pool = LedgerPool.VIEWER_NON_CASH,
            amountLabel = "+15 pts",
            currency = "POINTS_NON_CASH",
            cashConvertible = false,
            status = "RECORDED",
            sourceType = "AD_REWARD_NON_CASH",
            createdAt = 1_767_100_000_000L
        )

        assertEquals(LedgerPool.VIEWER_NON_CASH, viewerEntry.pool)
        assertEquals("POINTS_NON_CASH", viewerEntry.currency)
        assertFalse(viewerEntry.cashConvertible)
    }
}
