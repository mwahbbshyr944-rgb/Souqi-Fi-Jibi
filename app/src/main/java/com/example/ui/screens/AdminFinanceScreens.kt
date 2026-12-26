package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.AppSettingEntity
import com.example.data.db.AuditLogEntity
import com.example.data.db.ListingEntity
import com.example.data.db.PaymentRequestEntity
import com.example.data.db.ReportEntity
import com.example.data.db.UserEntity
import com.example.data.db.WalletEntity
import com.example.data.db.WalletLedgerEntity
import com.example.data.model.ListingStatus
import com.example.data.model.PaymentStatus
import com.example.data.model.Permissions
import com.example.data.model.formatDateTimeArabic
import com.example.data.model.formatSdg
import com.example.ui.components.DalalSubTopBar
import com.example.ui.components.ListingStatusChip
import com.example.ui.components.PaymentStatusChip
import com.example.ui.components.SouqiBrandEmblem
import com.example.ui.components.roleLabelAr
import com.example.ui.theme.NubianGold
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusRejected
import com.example.ui.theme.StatusRejectedBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminHubScreen(
    currentUser: UserEntity?,
    users: List<UserEntity>,
    paymentRequests: List<PaymentRequestEntity>,
    allLedger: List<WalletLedgerEntity>,
    allWallets: List<WalletEntity>,
    listings: List<ListingEntity>,
    reports: List<ReportEntity>,
    auditLogs: List<AuditLogEntity>,
    settings: List<AppSettingEntity>,
    onBack: () -> Unit,
    onOpenRoleSheet: () -> Unit,
    onApproveReceipt: (requestId: String, overrideAmount: Long?, note: String, onDone: () -> Unit) -> Unit,
    onRejectReceipt: (requestId: String, reason: String, onDone: () -> Unit) -> Unit,
    onModerateListing: (listingId: String, status: ListingStatus) -> Unit,
    onResolveReport: (reportId: String, status: String) -> Unit,
    onUpdateSetting: (AppSettingEntity, Int) -> Unit,
    onExportAuditCsv: () -> Unit,
) {
    val canReviewFinance = currentUser?.hasPermission(Permissions.FINANCE_REVIEW_RECEIPTS) == true
    val canOverrideAmount = currentUser?.hasPermission(Permissions.FINANCE_OVERRIDE_AMOUNT) == true
    val canModerate = currentUser?.hasPermission(Permissions.LISTINGS_MODERATE) == true
    val canManageSettings = currentUser?.hasPermission(Permissions.SETTINGS_MANAGE) == true
    val canExportAudit = currentUser?.hasPermission(Permissions.AUDIT_EXPORT) == true

    var activeTab by remember { mutableIntStateOf(if (canReviewFinance) 0 else 2) }
    var selectedReceipt by remember { mutableStateOf<PaymentRequestEntity?>(null) }

    val approvedTotal = remember(paymentRequests) {
        paymentRequests.filter { it.status == PaymentStatus.APPROVED.code }
            .sumOf { it.approvedAmountSdg ?: it.amountSdg }
    }
    val pendingTotal = remember(paymentRequests) {
        paymentRequests.filter { it.status == PaymentStatus.PENDING_REVIEW.code }
            .sumOf { it.amountSdg }
    }
    val packageRevenue = remember(allLedger) {
        allLedger.filter { it.direction == "debit" }.sumOf { it.amountSdg }
    }
    val walletsFloat = remember(allWallets) { allWallets.sumOf { it.balanceCached } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "لوحة إدارة سوقي في جيبي",
            subtitle = "SOUQI FI JEEBI • الدور: ${roleLabelAr(currentUser?.role ?: "user")}",
            onBack = onBack,
            actions = {
                if (activeTab == 3 && canExportAudit) {
                    IconButton(onClick = onExportAuditCsv, modifier = Modifier.testTag("export_audit_button")) {
                        Icon(Icons.Filled.Download, contentDescription = "تصدير CSV")
                    }
                }
                SouqiBrandEmblem(size = 34.dp, cornerRadius = 9.dp, modifier = Modifier.padding(end = 6.dp))
            },
        )

        // Sub-navigation Tabs
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val tabs = listOf(
                0 to "نظرة مالية",
                1 to "طابور الإيصالات (${paymentRequests.count { it.status == PaymentStatus.PENDING_REVIEW.code }})",
                2 to "المحتوى والبلاغات",
                3 to "سجل التدقيق",
                4 to "الحدود",
                5 to "المستخدمون (${users.size})",
            )
            items(tabs) { (idx, label) ->
                FilterChip(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    label = { Text(label) },
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (activeTab) {
                // FinanceOverviewScreen
                0 -> {
                    if (!canReviewFinance) {
                        item {
                            PermissionDeniedCard(
                                perm = Permissions.FINANCE_REVIEW_RECEIPTS,
                                onSwitchRole = onOpenRoleSheet,
                            )
                        }
                    } else {
                        item {
                            Text("FinanceOverviewScreen", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard("إجمالي الشحن المعتمد", formatSdg(approvedTotal), StatusApproved, StatusApprovedBg, Modifier.weight(1f))
                                KpiCard("بانتظار المراجعة", formatSdg(pendingTotal), StatusPending, StatusPendingBg, Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard("إيرادات الباقات", formatSdg(packageRevenue), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, Modifier.weight(1f))
                                KpiCard("سيولة المحافظ", formatSdg(walletsFloat), NubianGold, NubianGold.copy(alpha = 0.14f), Modifier.weight(1f))
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("الصلاحيات المالية المفعّلة لدورك", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = currentUser?.permissionsCsv?.replace(",", "  •  ").orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }

                // ReceiptsQueueScreen
                1 -> {
                    if (!canReviewFinance) {
                        item {
                            PermissionDeniedCard(
                                perm = Permissions.FINANCE_REVIEW_RECEIPTS,
                                onSwitchRole = onOpenRoleSheet,
                            )
                        }
                    } else {
                        item {
                            Text("ReceiptsQueueScreen — اضغط لفتح درج المراجعة", style = MaterialTheme.typography.titleMedium)
                        }
                        items(paymentRequests, key = { it.id }) { req ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (req.status == PaymentStatus.PENDING_REVIEW.code) 1.5.dp else 1.dp,
                                    color = if (req.status == PaymentStatus.PENDING_REVIEW.code) NubianGold else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("receipt_queue_${req.referenceCode}")
                                    .clickable { selectedReceipt = req },
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(req.userName, style = MaterialTheme.typography.titleMedium)
                                        PaymentStatusChip(req.status)
                                    }
                                    Text("${req.bankName} • مرجع: ${req.referenceCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(formatSdg(req.approvedAmountSdg ?: req.amountSdg), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                        Text(formatDateTimeArabic(req.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                // Moderation & Reports
                2 -> {
                    if (!canModerate) {
                        item {
                            PermissionDeniedCard(
                                perm = Permissions.LISTINGS_MODERATE,
                                onSwitchRole = onOpenRoleSheet,
                            )
                        }
                    } else {
                        item { Text("إعلانات بانتظار المراجعة", style = MaterialTheme.typography.titleMedium) }
                        val pendingListings = listings.filter { it.status == ListingStatus.PENDING.code }
                        if (pendingListings.isEmpty()) {
                            item { Text("لا توجد إعلانات معلقة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else {
                            items(pendingListings, key = { it.id }) { lst ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(lst.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                            ListingStatusChip(lst.status)
                                        }
                                        Text("${lst.sellerName} • ${formatSdg(lst.priceSdg)}", style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { onModerateListing(lst.id, ListingStatus.ACTIVE) }, modifier = Modifier.weight(1f)) {
                                                Text("نشر وقبول")
                                            }
                                            OutlinedButton(onClick = { onModerateListing(lst.id, ListingStatus.REJECTED) }, modifier = Modifier.weight(1f)) {
                                                Text("رفض")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Spacer(Modifier.height(6.dp))
                            Text("بلاغات المستخدمين", style = MaterialTheme.typography.titleMedium)
                        }
                        items(reports, key = { it.id }) { rep ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(rep.listingTitle, style = MaterialTheme.typography.titleSmall)
                                    Text("المُبلّغ: ${rep.reporterName} • السبب: ${rep.reasonAr}", style = MaterialTheme.typography.bodySmall)
                                    if (rep.status == "open") {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { onResolveReport(rep.id, "resolved") }, modifier = Modifier.weight(1f)) {
                                                Text("تمت المعالجة")
                                            }
                                            OutlinedButton(onClick = { onResolveReport(rep.id, "dismissed") }, modifier = Modifier.weight(1f)) {
                                                Text("تجاهل")
                                            }
                                        }
                                    } else {
                                        Text("الحالة: ${rep.status}", style = MaterialTheme.typography.labelSmall, color = StatusApproved)
                                    }
                                }
                            }
                        }
                    }
                }

                // AuditLogsScreen (Append-Only)
                3 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("AuditLogsScreen (Append-Only)", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(onClick = onExportAuditCsv) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("CSV")
                            }
                        }
                    }
                    items(auditLogs, key = { it.id }) { log ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(log.action, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                    Text(formatDateTimeArabic(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(log.detailsAr, style = MaterialTheme.typography.bodySmall)
                                Text("المنفّذ: ${log.actorName} (${log.actorRole})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                // Dynamic Limits Config
                4 -> {
                    if (!canManageSettings) {
                        item {
                            PermissionDeniedCard(
                                perm = Permissions.SETTINGS_MANAGE,
                                onSwitchRole = onOpenRoleSheet,
                            )
                        }
                    } else {
                        item { Text("حدود الصور والإعلانات القابلة للضبط", style = MaterialTheme.typography.titleMedium) }
                        items(settings, key = { it.key }) { setting ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(setting.labelAr, style = MaterialTheme.typography.titleSmall)
                                        Text(setting.groupAr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { onUpdateSetting(setting, setting.valueInt - 1) }) {
                                            Icon(Icons.Filled.Remove, contentDescription = "إنقاص")
                                        }
                                        Text("${setting.valueInt}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { onUpdateSetting(setting, setting.valueInt + 1) }) {
                                            Icon(Icons.Filled.Add, contentDescription = "زيادة")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Users & RBAC Directory
                5 -> {
                    item {
                        Text("إدارة المستخدمين والصلاحيات (RBAC)", style = MaterialTheme.typography.titleMedium)
                    }
                    items(users, key = { it.id }) { u ->
                        val walletBalance = allWallets.firstOrNull { it.userId == u.id }?.balanceCached ?: 0L
                        val activeAds = listings.count { it.sellerId == u.id && it.status == ListingStatus.ACTIVE.code }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(u.fullName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(999.dp)) {
                                        Text(
                                            text = roleLabelAr(u.role),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "${u.stateName} • ${u.cityName}" + if (u.phone.isNotBlank()) " • ${u.phone}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("الإعلانات النشطة: $activeAds", style = MaterialTheme.typography.labelSmall)
                                    Text("المحفظة: ${formatSdg(walletBalance)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                                if (u.permissionsCsv.isNotBlank()) {
                                    Text(
                                        text = u.permissionsCsv.replace(",", " • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NubianGold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ReceiptReviewDrawer (Modal Bottom Sheet)
    selectedReceipt?.let { receipt ->
        ReceiptReviewDrawer(
            receipt = receipt,
            canOverrideAmount = canOverrideAmount,
            onDismiss = { selectedReceipt = null },
            onApprove = { overrideAmt, note ->
                onApproveReceipt(receipt.id, overrideAmt, note) {
                    selectedReceipt = null
                }
            },
            onReject = { reason ->
                onRejectReceipt(receipt.id, reason) {
                    selectedReceipt = null
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReceiptReviewDrawer(
    receipt: PaymentRequestEntity,
    canOverrideAmount: Boolean,
    onDismiss: () -> Unit,
    onApprove: (overrideAmount: Long?, note: String) -> Unit,
    onReject: (reason: String) -> Unit,
) {
    val isPending = receipt.status == PaymentStatus.PENDING_REVIEW.code
    var overrideText by remember(receipt.id) { mutableStateOf(receipt.amountSdg.toString()) }
    var noteText by remember(receipt.id) { mutableStateOf("مطابق لكشف التحويل البنكي") }
    var rejectReason by remember(receipt.id) { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("ReceiptReviewDrawer", style = MaterialTheme.typography.headlineSmall)
                PaymentStatusChip(receipt.status)
            }
            Text("${receipt.userName} • ${receipt.bankName}", style = MaterialTheme.typography.titleMedium)
            Text("المرجع: ${receipt.referenceCode} • المبلغ المصرّح: ${formatSdg(receipt.amountSdg)}", style = MaterialTheme.typography.bodySmall)
            Text("SHA-256: ${receipt.receiptHash}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (isPending) {
                if (canOverrideAmount) {
                    OutlinedTextField(
                        value = overrideText,
                        onValueChange = { v -> overrideText = v.filter { it.isDigit() } },
                        label = { Text("تعديل المبلغ المعتمد (صلاحية finance.override_amount)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("ملاحظة الاعتماد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val parsed = overrideText.toLongOrNull()
                        val override = if (canOverrideAmount && parsed != null && parsed != receipt.amountSdg) parsed else null
                        onApprove(override, noteText)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusApproved),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("approve_receipt_button"),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("اعتماد ذري (approveReceiptTx)")
                }

                OutlinedTextField(
                    value = rejectReason,
                    onValueChange = { rejectReason = it },
                    label = { Text("سبب الرفض الإلزامي (5 أحرف على الأقل)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reject_reason_input"),
                )
                OutlinedButton(
                    onClick = { onReject(rejectReason) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRejected),
                    border = BorderStroke(1.dp, StatusRejected),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reject_receipt_button"),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("رفض نهائي (rejectReceiptTx)")
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusRejectedBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "حالة نهائية محمية (Immutable Trigger): لا يمكن تعديل أو إعادة تفعيل هذا الإيصال بعد ${if (receipt.status == PaymentStatus.APPROVED.code) "الاعتماد" else "الرفض"}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRejected,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    fg: Color,
    bg: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
            Text(value, style = MaterialTheme.typography.titleMedium, color = fg, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PermissionDeniedCard(perm: String, onSwitchRole: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StatusRejectedBg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = StatusRejected, modifier = Modifier.size(32.dp))
            Text("وصول مقيّد — 403 Forbidden", style = MaterialTheme.typography.titleMedium, color = StatusRejected)
            Text(
                text = "هذا القسم يتطلب صلاحية $perm. بدّل إلى دور «مدير / مراجع مالي» لتجربته.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Button(onClick = onSwitchRole) {
                Text("تبديل الدور")
            }
        }
    }
}
