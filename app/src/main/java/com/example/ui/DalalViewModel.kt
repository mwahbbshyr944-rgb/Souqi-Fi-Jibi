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
import com.example.data.db.ConversationEntity
import com.example.data.db.DalalDatabase
import com.example.data.db.ListingEntity
import com.example.data.db.ListingImageEntity
import com.example.data.db.LocationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.PackageEntity
import com.example.data.db.PaymentRequestEntity
import com.example.data.db.ReportEntity
import com.example.data.db.UserEntity
import com.example.data.db.UserSubscriptionEntity
import com.example.data.db.WalletEntity
import com.example.data.db.WalletLedgerEntity
import com.example.data.model.ListingStatus
import com.example.data.model.Permissions
import com.example.data.model.TxResult
import com.example.data.model.formatDateTimeArabic
import com.example.data.repo.DraftImageItem
import com.example.data.repo.MarketplaceRepository
import com.example.data.util.ImageCompressor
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
    data object Wallet : DalalRoute
    data object TopUpReceipt : DalalRoute
    data class ReceiptDetail(val requestId: String) : DalalRoute
    data class PackagesStore(val targetListingId: String? = null) : DalalRoute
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

    private val _currentUserId = MutableStateFlow("u_user")
    val currentUserId: StateFlow<String> = _currentUserId.asStateFlow()

    private val _selectedState = MutableStateFlow("كل السودان")
    val selectedState: StateFlow<String> = _selectedState.asStateFlow()

    private val _backStack = MutableStateFlow<List<DalalRoute>>(listOf(DalalRoute.Home))
    val backStack: StateFlow<List<DalalRoute>> = _backStack.asStateFlow()

    private val _roleSheetOpen = MutableStateFlow(false)
    val roleSheetOpen: StateFlow<Boolean> = _roleSheetOpen.asStateFlow()

    private val _lowDataMode = MutableStateFlow(true)
    val lowDataMode: StateFlow<Boolean> = _lowDataMode.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>()
    val messages = _messages.asSharedFlow()

    val users: StateFlow<List<UserEntity>> = repo.users
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categories: StateFlow<List<CategoryEntity>> = repo.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val locations: StateFlow<List<LocationEntity>> = repo.locations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val packages: StateFlow<List<PackageEntity>> = repo.packages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listings: StateFlow<List<ListingEntity>> = repo.listings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversations: StateFlow<List<ConversationEntity>> = repo.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPaymentRequests: StateFlow<List<PaymentRequestEntity>> = repo.paymentRequests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLedger: StateFlow<List<WalletLedgerEntity>> = repo.allLedger
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allWallets: StateFlow<List<WalletEntity>> = repo.allWallets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reports: StateFlow<List<ReportEntity>> = repo.reports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = repo.auditLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<List<AppSettingEntity>> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentWallet: StateFlow<WalletEntity?> = _currentUserId
        .flatMapLatest { repo.observeWallet(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentLedger: StateFlow<List<WalletLedgerEntity>> = _currentUserId
        .flatMapLatest { repo.observeLedger(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentUserPayments: StateFlow<List<PaymentRequestEntity>> = _currentUserId
        .flatMapLatest { repo.observeUserPayments(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentSubscriptions: StateFlow<List<UserSubscriptionEntity>> = _currentUserId
        .flatMapLatest { repo.observeUserSubscriptions(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentRoute: DalalRoute
        get() = _backStack.value.lastOrNull() ?: DalalRoute.Home

    init {
        viewModelScope.launch {
            repo.ensureSeeded()
        }
    }

    fun currentUser(): UserEntity? =
        users.value.firstOrNull { it.id == _currentUserId.value }

    fun navigate(route: DalalRoute, clearToRoot: Boolean = false) {
        _backStack.value = if (clearToRoot) listOf(route) else _backStack.value + route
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

    fun observeMessages(conversationId: String) = repo.observeMessages(conversationId)
    fun observeListingImages(listingId: String) = repo.observeListingImages(listingId)

    fun onListingOpened(listingId: String) {
        viewModelScope.launch { repo.incrementListingViews(listingId) }
    }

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

    fun submitBankakReceipt(
        bankName: String,
        accountHint: String,
        referenceCode: String,
        amountSdg: Long,
        receiptUriOrKey: String,
        receiptHash: String,
        onSuccess: (PaymentRequestEntity) -> Unit,
    ) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            when (
                val res = repo.submitBankakReceipt(
                    actor = user,
                    bankName = bankName,
                    accountHint = accountHint,
                    referenceCode = referenceCode,
                    amountSdg = amountSdg,
                    receiptUriOrKey = receiptUriOrKey,
                    receiptHash = receiptHash,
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

    fun approveReceipt(
        requestId: String,
        overrideAmountSdg: Long?,
        note: String,
        onDone: () -> Unit,
    ) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            when (val res = repo.approveReceiptTx(requestId, user, overrideAmountSdg, note)) {
                is TxResult.Success -> {
                    emit(res.messageAr, false, res.statusCode)
                    onDone()
                }
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun rejectReceipt(requestId: String, reason: String, onDone: () -> Unit) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            when (val res = repo.rejectReceiptTx(requestId, user, reason)) {
                is TxResult.Success -> {
                    emit(res.messageAr, false, res.statusCode)
                    onDone()
                }
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun purchasePackage(packageId: String, targetListingId: String?, onDone: () -> Unit = {}) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            when (val res = repo.purchasePackageTx(user, packageId, targetListingId)) {
                is TxResult.Success -> {
                    emit(res.messageAr, false, res.statusCode)
                    onDone()
                }
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun resolveReport(reportId: String, status: String) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            repo.resolveReport(user, reportId, status)
            emit("تم تحديث حالة البلاغ.", false, 200)
        }
    }

    fun updateSetting(setting: AppSettingEntity, newValue: Int) {
        val user = currentUser() ?: return
        viewModelScope.launch {
            when (val res = repo.updateSetting(user, setting, newValue)) {
                is TxResult.Success -> emit(res.messageAr, false, res.statusCode)
                is TxResult.Error -> emit(res.messageAr, true, res.statusCode)
            }
        }
    }

    fun exportAuditLogsCsv(context: Context) {
        val user = currentUser() ?: return
        if (!user.hasPermission(Permissions.AUDIT_EXPORT)) {
            emit("تصدير سجل التدقيق يتطلب صلاحية audit.export (403).", true, 403)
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
            putExtra(Intent.EXTRA_SUBJECT, "سجل تدقيق سوقي في جيبي (Append-Only)")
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
