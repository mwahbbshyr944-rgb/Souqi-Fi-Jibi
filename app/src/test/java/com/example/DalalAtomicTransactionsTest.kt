package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DalalDatabase
import com.example.data.db.UserEntity
import com.example.data.model.PaymentStatus
import com.example.data.model.TxResult
import com.example.data.repo.MarketplaceRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DalalAtomicTransactionsTest {
    private lateinit var db: DalalDatabase
    private lateinit var repo: MarketplaceRepository
    private lateinit var admin: UserEntity
    private lateinit var moderator: UserEntity
    private lateinit var normalUser: UserEntity

    @Before
    fun setup() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, DalalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = MarketplaceRepository(db)
        repo.ensureSeeded()
        val allUsers = repo.users.first()
        admin = allUsers.first { it.id == "u_admin" }
        moderator = allUsers.first { it.id == "u_mod" }
        normalUser = allUsers.first { it.id == "u_user" }
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun approveReceiptTx_enforcesRbac_creditsAtomically_andBlocksDoubleApproval() = runBlocking {
        val startBalance = repo.observeWallet("u_user").first()?.balanceCached ?: 0L

        // Moderator lacks finance.review_receipts -> 403
        val forbidden = repo.approveReceiptTx("pr_pending_1", moderator)
        assertTrue(forbidden is TxResult.Error && forbidden.statusCode == 403)

        // Admin approves -> 200 & balance increases by 250,000 SDG
        val approved = repo.approveReceiptTx("pr_pending_1", admin, idempotencyKey = "idem_t1")
        assertTrue(approved is TxResult.Success && approved.data.status == PaymentStatus.APPROVED.code)

        val afterBalance = repo.observeWallet("u_user").first()?.balanceCached ?: 0L
        assertEquals(startBalance + 250_000L, afterBalance)

        // Second approval with new key hits immutable status guard -> 409
        val secondTry = repo.approveReceiptTx("pr_pending_1", admin, idempotencyKey = "idem_t2")
        assertTrue(secondTry is TxResult.Error && secondTry.statusCode == 409)
    }

    @Test
    fun rejectReceiptTx_requiresReason_andBlocksReactivation() = runBlocking {
        val missingReason = repo.rejectReceiptTx("pr_pending_2", admin, reason = "لا")
        assertTrue(missingReason is TxResult.Error && missingReason.statusCode == 422)

        val rejected = repo.rejectReceiptTx("pr_pending_2", admin, reason = "المبلغ غير واصل في كشف البنك")
        assertTrue(rejected is TxResult.Success && rejected.data.status == PaymentStatus.REJECTED.code)

        val reactivate = repo.approveReceiptTx("pr_pending_2", admin, idempotencyKey = "idem_reactivate")
        assertTrue(reactivate is TxResult.Error && reactivate.statusCode == 409)
    }

    @Test
    fun purchasePackageTx_debitsAtomically_andBlocksInsufficientFunds() = runBlocking {
        // u_user starts at 125,000 SDG -> featured_7d (45,000) succeeds
        val ok = repo.purchasePackageTx(normalUser, "pkg_featured_7", targetListingId = "lst_4", idempotencyKey = "idem_buy_1")
        assertTrue(ok is TxResult.Success && ok.statusCode == 201)
        assertEquals(80_000L, repo.observeWallet("u_user").first()?.balanceCached)

        // store_pro (420,000) fails with 409 insufficient balance
        val fail = repo.purchasePackageTx(normalUser, "pkg_store_pro", idempotencyKey = "idem_buy_2")
        assertTrue(fail is TxResult.Error && fail.statusCode == 409)
        assertEquals(80_000L, repo.observeWallet("u_user").first()?.balanceCached)
    }

    @Test
    fun submitBankakReceipt_blocksDuplicateReference() = runBlocking {
        val dup = repo.submitBankakReceipt(
            actor = normalUser,
            bankName = "بنكك (بنك الخرطوم)",
            accountHint = "8842",
            referenceCode = "BNK-2026-78321",
            amountSdg = 50_000L,
            receiptUriOrKey = "receipt_x",
            receiptHash = "hash_unique_new",
        )
        assertTrue(dup is TxResult.Error && dup.statusCode == 409)
    }
}
