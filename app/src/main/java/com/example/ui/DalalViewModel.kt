package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppSettingEntity
import com.example.data.db.AuditLogEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.ChatThreadEntity
import com.example.data.db.ConversationEntity
import com.example.data.db.DalalDatabase
import com.example.data.db.ListingBoostEntity
import com.example.data.db.ListingEntity
import com.example.data.db.ListingImageEntity
import com.example.data.db.LocationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.PaymentRequestEntity
import com.example.data.db.ReportEntity
import com.example.data.db.SubscriptionEntity
import com.example.data.db.SubscriptionPlanEntity
import com.example.data.db.UserEntity
import com.example.data.model.AdminSession
import com.example.data.model.ListingStatus
import com.example.data.model.PaymentChannel
import com.example.data.model.Permissions
import com.example.data.model.TxResult
import com.example.data.model.formatDateTimeArabic
import com.example.data.remote.BackendHealthResult
import com.example.data.remote.SouqiApiClient
import com.example.data.repo.DraftImageItem
import com.example.data.repo.MarketplaceRepository
import com.example.data.util.ImageCompressor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface DalalRoute {
    data object Home : DalalRoute
    data object Categories : DalalRoute
    data object PostAd : DalalRoute
    data object Inbox : DalalRoute
    data object Account : DalalRoute
    data class SearchResults(
        val initialCategoryId: String? = null,
        val initialQuery: String = "",
    ) : DalalRoute
    data class ListingDetail(val listingId: String) : DalalRoute
    data class ChatRoom(val conversationId: String) : DalalRoute
    data object MyListings : DalalRoute
    data class Storefront(val sellerId: String) : DalalRoute
    data class Plans(val targetListingId: String? = null) : DalalRoute
    data class SubscriptionChat(
        val preselectedPlanId: String? = null,
        val targetListingId: String? = null,
    ) : DalalRoute
    data object AdminLogin : DalalRoute
    data object AdminHub : DalalRoute
    data object ArchitectureBlueprint : DalalRoute
}

data class UiMessage(
    val text: String,
    val isError: Boolean = false,
    val statusCode: Int? = null,
)

class DalalViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DalalDatabase.getInstance(application)
    private val repo = MarketplaceRepository(db)

    private val _currentUserId = MutableStateFlow("u_guest")
    val currentUserId: StateFlow<String> = _currentUserId.asStateFlow()

    private val _selectedState = MutableStateFlow("كل السودان")
    val selectedState: StateFlow<String> = _selectedState.asStateFlow()

    private val _backStack = MutableStateFlow<List<DalalRoute>>(listOf(DalalRoute.Home))
    val backStack: StateFlow<List<DalalRoute>> = _backStack.asStateFlow()

    private val _roleSheetOpen = MutableStateFlow(false)
    val roleSheetOpen: StateFlow<Boolean> = _roleSheetOpen.asStateFlow()

    private val _lowDataMode = MutableStateFlow(true)
    val lowDataMode: StateFlow<Boolean> = _lowDataMode.asStateFlow()

    private val _adminSession = MutableStateFlow<AdminSession?>(null)
    val adminSession: StateFlow<AdminSession?> = _adminSession.asStateFlow()

    private val _needsAdminSetup = MutableStateFlow(true)
    val needsAdminSetup: StateFlow<Boolean> = _needsAdminSetup.asStateFlow()

    private val _backendHealth = MutableStateFlow(
        BackendHealthResult(
            configured = SouqiApiClient.isConfigured,
            reachable = false,
            databaseConnected = false,
            messageAr = if (SouqiApiClient.isConfigured) {
                "جاهز للاتصال: ${SouqiApiClient.baseUrl}"
            } else {
                "وضع محلي جاهز للربط • أضف API_BASE_URL للاتصال بـ PostgreSQL"
            },
        ),
    )
    val backendHealth: StateFlow<BackendHealthResult> = _backendHealth.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>()
    val messages = _messages.asSharedFlow()

    val users: StateFlow<List<UserEntity>> = repo.users
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categories: StateFlow<List<CategoryEntity>> = repo.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val locations: StateFlow<List<LocationEntity>> = repo.locations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val plans: StateFlow<List<SubscriptionPlanEntity>> = repo.plans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listings: StateFlow<List<ListingEntity>> = repo.listings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversations: StateFlow<List<ConversationEntity>> = repo.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allChatThreads: StateFlow<List<ChatThreadEntity>> = repo.allChatThreads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPaymentRequests: StateFlow<List<PaymentRequestEntity>> = repo.paymentRequests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSubscriptions: StateFlow<List<SubscriptionEntity>> = repo.subscriptions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBoosts: StateFlow<List<ListingBoostEntity>> = repo.boosts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reports: StateFlow<List<ReportEntity>> = repo.reports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = repo.auditLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<List<AppSettingEntity>> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentChatThread: StateFlow<ChatThreadEntity?> = _currentUserId
        .flatMapLatest { repo.observeThreadForUser(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentThreadMessages: StateFlow<List<ChatMessageEntity>> = currentChatThread
        .flatMapLatest { thread ->
            if (thread == null) flowOf(emptyList()) else repo.observeThreadMessages(thread.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentUserPayments: StateFlow<List<PaymentRequestEntity>> = _currentUserId
        .flatMapLatest { repo.observeUserPayments(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentSubscriptions: StateFlow<List<SubscriptionEntity>> = _currentUserId
        .flatMapLatest { repo.observeUserSubscriptions(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentRoute: DalalRoute
        get() = _backStack.value.lastOrNull() ?: DalalRoute.Home

    init {
        viewModelScope.launch {
            repo.ensureSeeded()
            _needsAdminSetup.value = repo.needsAdminSetup()
        }
    }

    fun currentUser(): UserEntity? =
        users.value.firstOrNull { it.id == _currentUserId.value }

    fun navigate(route: DalalRoute, clearToRoot: Boolean = false) {
        val resolvedRoute = if (route is DalalRoute.AdminHub) {
            val session = _adminSession.value
            if (session == null || session.isExpired()) DalalRoute.AdminLogin else route
        } else {
            route
        }
        _backStack.value = if (clearToRoot) listOf(resolvedRoute) else _backStack.value + resolvedRoute
    }

    fun popBack(): Boolean {
        val stack = _backStack.value
        return if (stack.size > 1) {
            _backStack.value = stack.dropLast(1)
            true
        } else {
            false
        }
    }

    fun selectTab(route: DalalRoute) {
        _backStack.value = listOf(route)
    }

    fun setRoleSheetOpen(open: Boolean) {
        _roleSheetOpen.value = open
    }

    fun switchRole(userId: String) {
        _currentUserId.value = userId
        _roleSheetOpen.value = false
        val name = users.value.firstOrNull { it.id == userId }?.fullName ?: userId
        emit("تم التبديل إلى حساب: $name", isError = false)
    }

    fun setSelectedState(stateName: String) {
        _selectedState.value = stateName
    }

    fun toggleLowDataMode() {
        _lowDataMode.value = !_lowDataMode.value
    }

    fun checkBackendConnection() {
        viewModelScope.launch {
            val result = SouqiApiClient.checkHealth()
            _backendHealth.value = result
            emit(result.messageAr, isError = !result.databaseConnected)
        }
    }

    fun observeMessages(conversationId: String) = repo.observeMessages(conversationId)
    fun observeThreadMessages(threadId: String) = repo.observeThreadMessages(threadId)
    fun observeListingImages(listingId: String) = repo.observeListingImages(listingId)

    fun onListingOpened(listingId: String) {
        viewModelScope.launch { repo.incrementListingViews(listingId) }
    }

    fun openMySubscriptionChat(preselectedPlanId: String? = null, targetListingId: String? = null) {
        val user = currentUser()
        if (user == null || user.role == "guest") {
            emit("سجّل الدخول بحساب مستخدم لفتح غرفة الاشتراك الخاصة.", true, 401)
            _roleSheetOpen.value = true
            return
        }
        viewModelScope.launch {
            val thread = repo.ensurePrivateThread(user)
            repo.markThreadReadByUser(thread.id)
            navigate(DalalRoute.SubscriptionChat(preselectedPlanId, targetListingId))
        }
    }

    fun submitPaymentRequest(
        planId: String,
        channel: PaymentChannel,
        referenceNumber: String,
        amountSdg: Long,
        receiptUriOrKey: String,
        receiptSha256: String,
        targetListingId: String? = null,
        onSuccess: (PaymentRequestEntity) -> Unit = {},
    ) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            val idemKey = "idem_${user.id}_${planId}_${channel.name}_${referenceNumber.trim().uppercase()}"
            when (
                val res = repo.submitPaymentRequestTx(
                    actor = user,
                    planId = planId,
                    channel = channel,
                    referenceNumber = referenceNumber,
                    amountSdg = amountSdg,
                    receiptUriOrKey = receiptUriOrKey,
                    receiptSha256 = receiptSha256,
                    targetListingId = targetListingId,
                    idempotencyKey = idemKey,
                )
            ) {
                is TxResult.Success -> {
                    emit(res.messageAr, false, res.statusCode)
                    onSuccess(res.data)
                }
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun sendUserThreadMessage(body: String) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            val thread = repo.ensurePrivateThread(user)
            val key = "user_msg:${user.id}:${UUID.randomUUID().toString().take(8)}"
            repo.sendDedupThreadMessageTx(
                threadId = thread.id,
                targetUserId = user.id,
                senderId = user.id,
                senderRole = "user",
                eventType = "admin_reply",
                dedupKey = key,
                body = body,
            )
        }
    }

    fun sendAdminThreadReply(threadId: String, targetUserId: String, body: String) {
        val session = _adminSession.value ?: return
        viewModelScope.launch {
            val key = "admin_reply:$threadId:${UUID.randomUUID().toString().take(8)}"
            repo.sendDedupThreadMessageTx(
                threadId = threadId,
                targetUserId = targetUserId,
                senderId = session.userId,
                senderRole = "admin",
                eventType = "admin_reply",
                dedupKey = key,
                body = body,
            )
        }
    }

    fun markThreadReadByAdmin(threadId: String) {
        viewModelScope.launch { repo.markThreadReadByAdmin(threadId) }
    }

    // =========================================================================
    // Admin Auth (/admin/login)
    // =========================================================================
    fun setupAdmin(email: String, fullName: String, password: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            when (val res = repo.setupAdminAccount(email, fullName, password)) {
                is TxResult.Success -> {
                    _adminSession.value = res.data
                    _needsAdminSetup.value = false
                    emit(res.messageAr, false, res.statusCode)
                    navigate(DalalRoute.AdminHub)
                    onDone(true)
                }
                is TxResult.Error -> {
                    emit(res.messageAr, true, res.statusCode)
                    onDone(false)
                }
            }
        }
    }

    fun loginAdmin(email: String, password: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            when (val res = repo.loginAdmin(email, password)) {
                is TxResult.Success -> {
                    _adminSession.value = res.data
                    emit(res.messageAr, false, res.statusCode)
                    navigate(DalalRoute.AdminHub)
                    onDone(true)
                }
                is TxResult.Error -> {
                    emit(res.messageAr, true, res.statusCode)
                    onDone(false)
                }
            }
        }
    }

    fun refreshAdminSession() {
        val current = _adminSession.value ?: return
        viewModelScope.launch {
            when (val res = repo.refreshAdminSession(current)) {
                is TxResult.Success -> {
                    _adminSession.value = res.data
                    emit(res.messageAr, false, res.statusCode)
                }
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun logoutAdmin() {
        val current = _adminSession.value
        _adminSession.value = null
        viewModelScope.launch {
            repo.logoutAdmin(current)
            emit("تم تسجيل الخروج من لوحة الإدارة.", false, 200)
            popBack()
        }
    }

    fun approvePaymentRequest(requestId: String, onDone: () -> Unit = {}) {
        val session = _adminSession.value
        val actor = users.value.firstOrNull { it.id == session?.userId }
        if (session == null || actor == null) {
            emit("يجب تسجيل الدخول من صفحة الأدمن أولاً.", true, 401)
            navigate(DalalRoute.AdminLogin)
            return
        }
        viewModelScope.launch {
            when (val res = repo.approvePaymentRequestTx(requestId, actor)) {
                is TxResult.Success -> {
                    emit(res.messageAr, false, res.statusCode)
                    onDone()
                }
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun rejectPaymentRequest(requestId: String, reason: String, onDone: () -> Unit = {}) {
        val session = _adminSession.value
        val actor = users.value.firstOrNull { it.id == session?.userId }
        if (session == null || actor == null) {
            emit("يجب تسجيل الدخول من صفحة الأدمن أولاً.", true, 401)
            navigate(DalalRoute.AdminLogin)
            return
        }
        viewModelScope.launch {
            when (val res = repo.rejectPaymentRequestTx(requestId, actor, reason)) {
                is TxResult.Success -> {
                    emit(res.messageAr, false, res.statusCode)
                    onDone()
                }
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun updatePlanPrice(plan: SubscriptionPlanEntity, newPriceSdg: Long) {
        val session = _adminSession.value
        val actor = users.value.firstOrNull { it.id == session?.userId }
        if (session == null || actor == null) {
            emit("تعديل الأسعار يتطلب تسجيل دخول الأدمن.", true, 401)
            return
        }
        viewModelScope.launch {
            when (val res = repo.updatePlanPrice(actor, plan, newPriceSdg)) {
                is TxResult.Success -> emit(res.messageAr, false, res.statusCode)
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    // =========================================================================
    // Marketplace Actions
    // =========================================================================
    fun startChatForListing(listing: ListingEntity) {
        val user = currentUser() ?: return
        if (user.role == "guest") {
            emit("يرجى التبديل لحساب مستخدم أو متجر للمراسلة.", isError = true, statusCode = 401)
            _roleSheetOpen.value = true
            return
        }
        viewModelScope.launch {
            val convId = repo.openOrCreateConversation(user, listing)
            navigate(DalalRoute.ChatRoom(convId))
        }
    }

    fun sendChatMessage(conversationId: String, text: String, offerPriceSdg: Long? = null) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            repo.sendMessage(conversationId, user, text, offerPriceSdg)
        }
    }

    suspend fun compressPhoto(uri: Uri) = ImageCompressor.compressPickedImage(getApplication(), uri)

    fun submitListing(
        categoryId: String,
        subCategoryName: String,
        title: String,
        description: String,
        priceSdg: Long,
        negotiable: Boolean,
        conditionAr: String,
        stateAr: String,
        cityAr: String,
        neighborhoodAr: String,
        images: List<DraftImageItem>,
        saveAsDraft: Boolean,
        isFeaturedRequest: Boolean = false,
        onSuccess: (ListingEntity) -> Unit,
    ) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            when (
                val res = repo.createListingOrDraft(
                    actor = user,
                    categoryId = categoryId,
                    subCategoryName = subCategoryName,
                    title = title,
                    description = description,
                    priceSdg = priceSdg,
                    negotiable = negotiable,
                    conditionAr = conditionAr,
                    stateAr = stateAr,
                    cityAr = cityAr,
                    neighborhoodAr = neighborhoodAr,
                    images = images,
                    saveAsDraft = saveAsDraft,
                    isFeaturedRequest = isFeaturedRequest,
                )
            ) {
                is TxResult.Success -> {
                    emit(res.messageAr, isError = false, statusCode = res.statusCode)
                    onSuccess(res.data)
                }
                is TxResult.Error -> emit(res.messageAr, isError = true, statusCode = res.statusCode)
            }
        }
    }

    fun bumpListing(listingId: String) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            when (val res = repo.bumpListing(user, listingId)) {
                is TxResult.Success -> emit(res.messageAr, false, res.statusCode)
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun markListingStatus(listingId: String, status: ListingStatus) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            when (val res = repo.markListingStatus(user, listingId, status)) {
                is TxResult.Success -> emit(res.messageAr, false, res.statusCode)
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun resolveReport(reportId: String, status: String) {
        val session = _adminSession.value
        val actor = users.value.firstOrNull { it.id == session?.userId } ?: currentUser() ?: return
        viewModelScope.launch {
            repo.resolveReport(actor, reportId, status)
            emit("تم تحديث حالة البلاغ.", false, 200)
        }
    }

    fun updateSetting(setting: AppSettingEntity, newValue: Int) {
        val session = _adminSession.value
        val actor = users.value.firstOrNull { it.id == session?.userId }
        if (session == null || actor == null) {
            emit("تعديل الإعدادات يتطلب تسجيل دخول الأدمن.", true, 401)
            return
        }
        viewModelScope.launch {
            when (val res = repo.updateSetting(actor, setting, newValue)) {
                is TxResult.Success -> emit(res.messageAr, false, res.statusCode)
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun exportAuditLogsCsv(context: Context) {
        val session = _adminSession.value
        if (session == null || !session.hasPermission(Permissions.AUDIT_EXPORT)) {
            emit("تصدير سجل التدقيق يتطلب تسجيل دخول الأدمن وصلاحية audit.export.", true, 403)
            return
        }
        val header = "id,timestamp,actor_name,actor_role,action,target_type,target_id,previous_state,new_state,details"
        val rows = auditLogs.value.joinToString("\n") { log ->
            listOf(
                log.id,
                formatDateTimeArabic(log.createdAt),
                log.actorName,
                log.actorRole,
                log.action,
                log.targetType,
                log.targetId,
                log.previousState.orEmpty(),
                log.newState.orEmpty(),
                log.detailsAr.replace(",", " "),
            ).joinToString(",") { "\"$it\"" }
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "سجل تدقيق سوقي في جيبي")
            putExtra(Intent.EXTRA_TEXT, "$header\n$rows")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "تصدير سجل التدقيق CSV"))
        emit("تم تجهيز ملف CSV لتصدير ${auditLogs.value.size} سجل تدقيق.", false, 200)
    }

    private fun emit(text: String, isError: Boolean, statusCode: Int? = null) {
        viewModelScope.launch { _messages.emit(UiMessage(text, isError, statusCode)) }
    }
}
