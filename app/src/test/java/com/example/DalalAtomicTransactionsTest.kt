package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DalalDatabase
import com.example.data.model.PaymentChannel
import com.example.data.model.PaymentStatus
import com.example.data.model.TxResult
import com.example.data.repo.MarketplaceRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            DalalDatabase::class.java,
        ).allowMainThreadQueries().build()
        repo = MarketplaceRepository(db)
        repo.ensureSeeded()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun demoAccountAhmedIsCompletelyRemoved() = runBlocking {
        assertNull(db.userDao().getById("u_user"))
        val allUsers = db.userDao().observeAll().first()
        assertFalse(allUsers.any { it.fullName.contains("أحمد") })
        val allThreads = repo.allChatThreads.first()
        assertFalse(allThreads.any { it.id == "thr_u_user" || it.userId == "u_user" })
    }

    @Test
    fun officialSixPlansMatchApprovedSdgPrices() = runBlocking {
        val plans = repo.plans.first().associateBy { it.id }
        assertEquals(6, plans.size)
        assertEquals(3_500L, plans["plan_weekly"]?.priceSdg)
        assertEquals(10_000L, plans["plan_monthly"]?.priceSdg)
        assertEquals(25_000L, plans["plan_quarterly"]?.priceSdg)
        assertEquals(80_000L, plans["plan_yearly"]?.priceSdg)
        assertEquals(1_000L, plans["boost_featured_7d"]?.priceSdg)
        assertEquals(500L, plans["boost_bump_once"]?.priceSdg)
    }

    @Test
    fun duplicateReferenceWithinSameChannelIsBlockedWith409() = runBlocking {
        val store = db.userDao().getById("u_store")!!
        val first = repo.submitPaymentRequestTx(
            actor = store,
            planId = "plan_weekly",
            channel = PaymentChannel.BANK_OF_KHARTOUM,
            referenceNumber = "REF-UNIQUE-991",
            amountSdg = 3_500L,
            receiptUriOrKey = "receipt_a",
            receiptSha256 = "sha_a",
            idempotencyKey = "idem_a_1",
        )
        assertTrue(first is TxResult.Success)

        val sameChannelDup = repo.submitPaymentRequestTx(
            actor = store,
            planId = "plan_weekly",
            channel = PaymentChannel.BANK_OF_KHARTOUM,
            referenceNumber = "REF-UNIQUE-991",
            amountSdg = 3_500L,
            receiptUriOrKey = "receipt_b",
            receiptSha256 = "sha_b",
            idempotencyKey = "idem_b_2",
        )
        assertTrue(sameChannelDup is TxResult.Error)
        assertEquals(409, (sameChannelDup as TxResult.Error).statusCode)

        val differentChannelSameRef = repo.submitPaymentRequestTx(
            actor = store,
            planId = "plan_weekly",
            channel = PaymentChannel.MY_CASHY,
            referenceNumber = "REF-UNIQUE-991",
            amountSdg = 3_500L,
            receiptUriOrKey = "receipt_c",
            receiptSha256 = "sha_c",
            idempotencyKey = "idem_c_3",
        )
        assertTrue(differentChannelSameRef is TxResult.Success)
    }

    @Test
    fun dedupKeyPreventsDuplicateChatNotification() = runBlocking {
        val store = db.userDao().getById("u_store")!!
        val thread = repo.ensurePrivateThread(store)
        val firstSent = repo.sendDedupThreadMessageTx(
            threadId = thread.id,
            targetUserId = store.id,
            senderId = "u_admin",
            senderRole = "system",
            eventType = "payment_approved",
            dedupKey = "event:test:dedup_001",
            body = "إشعار تجريبي",
        )
        val secondSent = repo.sendDedupThreadMessageTx(
            threadId = thread.id,
            targetUserId = store.id,
            senderId = "u_admin",
            senderRole = "system",
            eventType = "payment_approved",
            dedupKey = "event:test:dedup_001",
            body = "إشعار تجريبي مكرر",
        )
        assertTrue(firstSent)
        assertFalse(secondSent)
    }

    @Test
    fun approveActivatesSubscriptionAndBlocksFinalReceiptMutation() = runBlocking {
        val admin = db.userDao().getById("u_admin")!!
        val moderator = db.userDao().getById("u_mod")!!
        val store = db.userDao().getById("u_store")!!

        // Non-admin RBAC blocked (403)
        val modAttempt = repo.approvePaymentRequestTx("pr_pending_2", moderator, "idem_mod_1")
        assertTrue(modAttempt is TxResult.Error)
        assertEquals(403, (modAttempt as TxResult.Error).statusCode)

        // Admin approves pr_pending_2 (plan_quarterly = 25,000 SDG)
        val approved = repo.approvePaymentRequestTx("pr_pending_2", admin, "idem_admin_app_1")
        assertTrue(approved is TxResult.Success)
        assertEquals(PaymentStatus.APPROVED.code, (approved as TxResult.Success).data.status)

        val subs = repo.observeUserSubscriptions(store.id).first()
        assertTrue(subs.any { it.paymentRequestId == "pr_pending_2" && it.planId == "plan_quarterly" })

        // Attempt to reject an already-approved receipt -> 409 immutable guard
        val mutateAttempt = repo.rejectPaymentRequestTx("pr_pending_2", admin, "سبب متأخر", "idem_admin_rej_after")
        assertTrue(mutateAttempt is TxResult.Error)
        assertEquals(409, (mutateAttempt as TxResult.Error).statusCode)
    }

    @Test
    fun rejectRequiresReasonAndAdminAuthLogsEvents() = runBlocking {
        val admin = db.userDao().getById("u_admin")!!
        val tooShort = repo.rejectPaymentRequestTx("pr_pending_2", admin, "لا", "idem_short_reason")
        assertTrue(tooShort is TxResult.Error)
        assertEquals(422, (tooShort as TxResult.Error).statusCode)

        val setup = repo.setupAdminAccount("admin@souqifijeebi.sd", "مدير النظام", "StrongPass#2026")
        assertTrue(setup is TxResult.Success)
        val badLogin = repo.loginAdmin("admin@souqifijeebi.sd", "wrong")
        assertEquals(401, (badLogin as TxResult.Error).statusCode)
        val goodLogin = repo.loginAdmin("admin@souqifijeebi.sd", "StrongPass#2026")
        assertTrue(goodLogin is TxResult.Success)
        repo.logoutAdmin((goodLogin as TxResult.Success).data)

        val actions = repo.auditLogs.first().map { it.action }
        assertTrue(actions.contains("admin.setup"))
        assertTrue(actions.contains("admin.login.failed"))
        assertTrue(actions.contains("admin.login.success"))
        assertTrue(actions.contains("admin.logout"))
    }
}
