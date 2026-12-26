package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ListingStatus
import com.example.data.model.PaymentStatus
import com.example.ui.DalalRoute
import com.example.ui.DalalViewModel
import com.example.ui.components.RoleSwitcherSheet
import com.example.ui.components.SouqiBrandEmblem
import com.example.ui.components.SouqiSplashOverlay
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AdminHubScreen
import com.example.ui.screens.ArchitectureBlueprintScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.ChatRoomScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.ListingDetailScreen
import com.example.ui.screens.MyListingsScreen
import com.example.ui.screens.PackagesStoreScreen
import com.example.ui.screens.PaymentReceiptDetailScreen
import com.example.ui.screens.PostAdScreen
import com.example.ui.screens.SearchResultsScreen
import com.example.ui.screens.StorefrontScreen
import com.example.ui.screens.TopUpReceiptScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusRejected

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                DalalApp()
            }
        }
    }
}

private data class NavTabItem(
    val route: DalalRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

@Composable
fun DalalApp(vm: DalalViewModel = viewModel()) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showSplash by remember { mutableStateOf(true) }

    val backStack by vm.backStack.collectAsStateWithLifecycle()
    val currentRoute = backStack.lastOrNull() ?: DalalRoute.Home
    val roleSheetOpen by vm.roleSheetOpen.collectAsStateWithLifecycle()
    val selectedState by vm.selectedState.collectAsStateWithLifecycle()
    val lowDataMode by vm.lowDataMode.collectAsStateWithLifecycle()

    val users by vm.users.collectAsStateWithLifecycle()
    val currentUserId by vm.currentUserId.collectAsStateWithLifecycle()
    val currentUser = remember(users, currentUserId) { users.firstOrNull { it.id == currentUserId } }
    val categories by vm.categories.collectAsStateWithLifecycle()
    val locations by vm.locations.collectAsStateWithLifecycle()
    val packages by vm.packages.collectAsStateWithLifecycle()
    val listings by vm.listings.collectAsStateWithLifecycle()
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val allPayments by vm.allPaymentRequests.collectAsStateWithLifecycle()
    val userPayments by vm.currentUserPayments.collectAsStateWithLifecycle()
    val allLedger by vm.allLedger.collectAsStateWithLifecycle()
    val userLedger by vm.currentLedger.collectAsStateWithLifecycle()
    val allWallets by vm.allWallets.collectAsStateWithLifecycle()
    val currentWallet by vm.currentWallet.collectAsStateWithLifecycle()
    val currentSubs by vm.currentSubscriptions.collectAsStateWithLifecycle()
    val reports by vm.reports.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    val pendingReceiptsCount = remember(allPayments) {
        allPayments.count { it.status == PaymentStatus.PENDING_REVIEW.code }
    }
    val myListings = remember(listings, currentUserId) {
        listings.filter { it.sellerId == currentUserId }
    }
    val myActiveCount = remember(myListings) {
        myListings.count { it.status == ListingStatus.ACTIVE.code }
    }

    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            val prefix = msg.statusCode?.let { "[$it] " }.orEmpty()
            snackbarHostState.showSnackbar("$prefix${msg.text}")
        }
    }

    val navTabs = remember {
        listOf(
            NavTabItem(DalalRoute.Home, "الرئيسية", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            NavTabItem(DalalRoute.Categories, "الأقسام", Icons.Filled.Category, Icons.Outlined.Category, "nav_categories"),
            NavTabItem(DalalRoute.PostAd, "أضف إعلان", Icons.Filled.AddCircle, Icons.Outlined.AddCircleOutline, "nav_post"),
            NavTabItem(DalalRoute.Inbox, "الرسائل", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_inbox"),
            NavTabItem(DalalRoute.Account, "حسابي", Icons.Filled.Person, Icons.Outlined.Person, "nav_account"),
        )
    }
    val isRootTab = navTabs.any { it.route == currentRoute }

    BackHandler(enabled = backStack.size > 1) {
        vm.popBack()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    val isErr = data.visuals.message.contains("[4") || data.visuals.message.contains("[5")
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (isErr) StatusRejected else StatusApproved,
                        contentColor = Color.White,
                    )
                }
            },
            bottomBar = {
                if (isRootTab && !useRail) {
                    NavigationBar {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.selectTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isRootTab && useRail) {
                    NavigationRail(
                        header = {
                            SouqiBrandEmblem(
                                size = 40.dp,
                                cornerRadius = 11.dp,
                                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                            )
                        },
                    ) {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { vm.selectTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
                        when (val route = currentRoute) {
                            DalalRoute.Home -> HomeScreen(
                                currentUser = currentUser,
                                wallet = currentWallet,
                                categories = categories,
                                listings = listings,
                                selectedState = selectedState,
                                lowDataMode = lowDataMode,
                                pendingReceiptsCount = pendingReceiptsCount,
                                onSelectState = vm::setSelectedState,
                                onOpenSearch = { cat, q -> vm.navigate(DalalRoute.SearchResults(cat, q)) },
                                onOpenListing = { id ->
                                    vm.onListingOpened(id)
                                    vm.navigate(DalalRoute.ListingDetail(id))
                                },
                                onOpenRoleSheet = { vm.setRoleSheetOpen(true) },
                                onOpenWallet = { vm.navigate(DalalRoute.Wallet) },
                                onOpenPackages = { vm.navigate(DalalRoute.PackagesStore()) },
                                onOpenAdmin = { vm.navigate(DalalRoute.AdminHub) },
                                onToggleLowData = vm::toggleLowDataMode,
                            )

                            DalalRoute.Categories -> CategoriesScreen(
                                categories = categories,
                                listings = listings,
                                onSelectCategory = { catId -> vm.navigate(DalalRoute.SearchResults(catId, "")) },
                                onOpenSearch = { vm.navigate(DalalRoute.SearchResults()) },
                            )

                            DalalRoute.PostAd -> PostAdScreen(
                                currentUser = currentUser,
                                categories = categories,
                                locations = locations,
                                settings = settings,
                                onCompressPhoto = vm::compressPhoto,
                                onPublish = { catId, subName, title, desc, price, neg, cond, st, ct, hd, imgs, draft, feat ->
                                    vm.submitListing(
                                        categoryId = catId,
                                        subCategoryName = subName,
                                        title = title,
                                        description = desc,
                                        priceSdg = price,
                                        negotiable = neg,
                                        conditionAr = cond,
                                        stateAr = st,
                                        cityAr = ct,
                                        neighborhoodAr = hd,
                                        images = imgs,
                                        saveAsDraft = draft,
                                        isFeaturedRequest = feat,
                                        onSuccess = { created ->
                                            if (draft) {
                                                vm.navigate(DalalRoute.MyListings)
                                            } else {
                                                vm.navigate(DalalRoute.ListingDetail(created.id))
                                            }
                                        },
                                    )
                                },
                                onOpenRoleSheet = { vm.setRoleSheetOpen(true) },
                            )

                            DalalRoute.Inbox -> InboxScreen(
                                conversations = conversations,
                                onOpenConversation = { id -> vm.navigate(DalalRoute.ChatRoom(id)) },
                            )

                            DalalRoute.Account -> AccountScreen(
                                currentUser = currentUser,
                                wallet = currentWallet,
                                pendingReceiptsCount = pendingReceiptsCount,
                                myActiveCount = myActiveCount,
                                onOpenRoleSheet = { vm.setRoleSheetOpen(true) },
                                onOpenWallet = { vm.navigate(DalalRoute.Wallet) },
                                onOpenTopUp = { vm.navigate(DalalRoute.TopUpReceipt) },
                                onOpenPackages = { vm.navigate(DalalRoute.PackagesStore()) },
                                onOpenMyListings = { vm.navigate(DalalRoute.MyListings) },
                                onOpenStorefront = { vm.navigate(DalalRoute.Storefront("u_store")) },
                                onOpenAdmin = { vm.navigate(DalalRoute.AdminHub) },
                                onOpenBlueprint = { vm.navigate(DalalRoute.ArchitectureBlueprint) },
                            )

                            is DalalRoute.SearchResults -> SearchResultsScreen(
                                categories = categories,
                                listings = listings,
                                initialCategoryId = route.initialCategoryId,
                                initialQuery = route.initialQuery,
                                onOpenListing = { id ->
                                    vm.onListingOpened(id)
                                    vm.navigate(DalalRoute.ListingDetail(id))
                                },
                                onBack = { vm.popBack() },
                            )

                            is DalalRoute.ListingDetail -> {
                                val listing = listings.firstOrNull { it.id == route.listingId }
                                val images by vm.observeListingImages(route.listingId)
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                if (listing != null) {
                                    ListingDetailScreen(
                                        listing = listing,
                                        images = images,
                                        currentUser = currentUser,
                                        onBack = { vm.popBack() },
                                        onChatSeller = { vm.startChatForListing(listing) },
                                        onOpenStorefront = { sellerId -> vm.navigate(DalalRoute.Storefront(sellerId)) },
                                        onBumpListing = { vm.bumpListing(listing.id) },
                                        onPromoteListing = { vm.navigate(DalalRoute.PackagesStore(listing.id)) },
                                        onMarkSold = { vm.markListingStatus(listing.id, ListingStatus.SOLD) },
                                    )
                                }
                            }

                            is DalalRoute.ChatRoom -> {
                                val conv = conversations.firstOrNull { it.id == route.conversationId }
                                val msgs by vm.observeMessages(route.conversationId)
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                if (conv != null) {
                                    ChatRoomScreen(
                                        conversation = conv,
                                        messages = msgs,
                                        currentUser = currentUser,
                                        onBack = { vm.popBack() },
                                        onSendMessage = { text, offer -> vm.sendChatMessage(conv.id, text, offer) },
                                    )
                                }
                            }

                            DalalRoute.MyListings -> MyListingsScreen(
                                listings = myListings,
                                onBack = { vm.popBack() },
                                onOpenListing = { id -> vm.navigate(DalalRoute.ListingDetail(id)) },
                                onBump = vm::bumpListing,
                                onPromote = { id -> vm.navigate(DalalRoute.PackagesStore(id)) },
                                onMarkSold = { id -> vm.markListingStatus(id, ListingStatus.SOLD) },
                            )

                            is DalalRoute.Storefront -> StorefrontScreen(
                                seller = users.firstOrNull { it.id == route.sellerId },
                                listings = listings.filter { it.sellerId == route.sellerId },
                                onBack = { vm.popBack() },
                                onOpenListing = { id -> vm.navigate(DalalRoute.ListingDetail(id)) },
                            )

                            DalalRoute.Wallet -> WalletScreen(
                                wallet = currentWallet,
                                ledger = userLedger,
                                payments = userPayments,
                                subscriptions = currentSubs,
                                onBack = { vm.popBack() },
                                onOpenTopUp = { vm.navigate(DalalRoute.TopUpReceipt) },
                                onOpenPackages = { vm.navigate(DalalRoute.PackagesStore()) },
                                onOpenReceiptDetail = { id -> vm.navigate(DalalRoute.ReceiptDetail(id)) },
                            )

                            DalalRoute.TopUpReceipt -> TopUpReceiptScreen(
                                onBack = { vm.popBack() },
                                onCompressPhoto = vm::compressPhoto,
                                onSubmit = { bank, hint, ref, amt, uri, hash ->
                                    vm.submitBankakReceipt(bank, hint, ref, amt, uri, hash) { created ->
                                        vm.popBack()
                                        vm.navigate(DalalRoute.ReceiptDetail(created.id))
                                    }
                                },
                            )

                            is DalalRoute.ReceiptDetail -> {
                                val req = allPayments.firstOrNull { it.id == route.requestId }
                                if (req != null) {
                                    PaymentReceiptDetailScreen(request = req, onBack = { vm.popBack() })
                                }
                            }

                            is DalalRoute.PackagesStore -> PackagesStoreScreen(
                                packages = packages,
                                wallet = currentWallet,
                                myListings = myListings,
                                initialTargetListingId = route.targetListingId,
                                onBack = { vm.popBack() },
                                onOpenTopUp = { vm.navigate(DalalRoute.TopUpReceipt) },
                                onPurchase = { pkgId, lstId -> vm.purchasePackage(pkgId, lstId) },
                            )

                            DalalRoute.AdminHub -> AdminHubScreen(
                                currentUser = currentUser,
                                users = users,
                                paymentRequests = allPayments,
                                allLedger = allLedger,
                                allWallets = allWallets,
                                listings = listings,
                                reports = reports,
                                auditLogs = auditLogs,
                                settings = settings,
                                onBack = { vm.popBack() },
                                onOpenRoleSheet = { vm.setRoleSheetOpen(true) },
                                onApproveReceipt = vm::approveReceipt,
                                onRejectReceipt = vm::rejectReceipt,
                                onModerateListing = vm::markListingStatus,
                                onResolveReport = vm::resolveReport,
                                onUpdateSetting = vm::updateSetting,
                                onExportAuditCsv = { vm.exportAuditLogsCsv(context) },
                            )

                            DalalRoute.ArchitectureBlueprint -> ArchitectureBlueprintScreen(
                                onBack = { vm.popBack() },
                            )
                        }
                    }
                }
            }
        }
    }

    if (roleSheetOpen) {
        RoleSwitcherSheet(
            users = users,
            currentUserId = currentUserId,
            onSelect = vm::switchRole,
            onDismiss = { vm.setRoleSheetOpen(false) },
        )
    }

    SouqiSplashOverlay(
        visible = showSplash,
        onFinished = { showSplash = false },
    )
}
