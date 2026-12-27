package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.AppSettingEntity
import com.example.data.db.AuditLogEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.ChatThreadEntity
import com.example.data.db.ListingEntity
import com.example.data.db.PaymentRequestEntity
import com.example.data.db.ReportEntity
import com.example.data.db.SubscriptionEntity
import com.example.data.db.SubscriptionPlanEntity
import com.example.data.db.UserEntity
import com.example.data.model.AdminSession
import com.example.data.model.ListingStatus
import com.example.data.model.PaymentStatus
import com.example.data.model.formatDateTimeArabic
import com.example.data.model.formatSdg
import com.example.ui.components.DalalSubTopBar
import com.example.ui.components.PaymentStatusChip
import com.example.ui.components.roleLabelAr
import com.example.ui.theme.NileEmerald
import com.example.ui.theme.NubianGold
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusRejected
import kotlinx.coroutines.flow.Flow

@Composable
fun AdminHubScreen(
    adminSession: AdminSession?,
    users: List<UserEntity>,
    chatThreads: List<ChatThreadEntity>,
    paymentRequests: List<PaymentRequestEntity>,
    subscriptions: List<SubscriptionEntity>,
    plans: List<SubscriptionPlanEntity>,
    listings: List<ListingEntity>,
    reports: List<ReportEntity>,
    auditLogs: List<AuditLogEntity>,
    settings: List<AppSettingEntity>,
    observeThreadMessages: (String) -> Flow<List<ChatMessageEntity>>,
    onMarkThreadReadByAdmin: (String) -> Unit,
    onSendAdminReply: (threadId: String, targetUserId: String, body: String) -> Unit,
    onBack: () -> Unit,
    onRequireLogin: () -> Unit,
    onRefreshSession: () -> Unit,
    onLogout: () -> Unit,
    onApproveRequest: (String) -> Unit,
    onRejectRequest: (String, String) -> Unit,
    onUpdatePlanPrice: (SubscriptionPlanEntity, Long) -> Unit,
    onModerateListing: (String, ListingStatus) -> Unit,
    onResolveReport: (String, String) -> Unit,
    onUpdateSetting: (AppSettingEntity, Int) -> Unit,
    onExportAuditCsv: () -> Unit,
) {
    BackHandler(onBack = onBack)

    if (adminSession == null || adminSession.isExpired()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = NileEmerald, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(12.dp))
            Text("الجلسة غير مفعّلة أو منتهية الصلاحية", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onRequireLogin,
                colors = ButtonDefaults.buttonColors(containerColor = NileEmerald),
            ) {
                Text("الذهاب إلى /admin/login")
            }
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeThread by remember { mutableStateOf<ChatThreadEntity?>(null) }
    var rejectTarget by remember { mutableStateOf<PaymentRequestEntity?>(null) }
    var editPlanTarget by remember { mutableStateOf<SubscriptionPlanEntity?>(null) }

    val pendingCount = remember(paymentRequests) {
        paymentRequests.count { it.status == PaymentStatus.PENDING_REVIEW.code }
    }
    val activeSubsCount = remember(subscriptions) {
        subscriptions.count { it.status == "active" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "لوحة الإدارة والمراجعة",
            subtitle = "${adminSession.email} • ${adminSession.tokenPreview}",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = onRefreshSession,
                    modifier = Modifier.testTag("admin_refresh_session_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "تجديد الجلسة", tint = NileEmerald)
                }
                IconButton(
                    onClick = onLogout,
                    modifier = Modifier.testTag("admin_logout_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "تسجيل الخروج", tint = StatusRejected)
                }
            },
        )

        // KPI Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AdminKpiCard("قيد المراجعة", "$pendingCount", StatusPending, Modifier.weight(1f))
            AdminKpiCard("غرف خاصة", "${chatThreads.size}", NileEmerald, Modifier.weight(1f))
            AdminKpiCard("اشتراكات نشطة", "$activeSubsCount", StatusApproved, Modifier.weight(1f))
        }

        val tabs = listOf("الغرف والطلبات", "التسعير", "المحتوى", "التدقيق")
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = {
                        selectedTab = idx
                        activeThread = null
                    },
                    text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }

        when (selectedTab) {
            0 -> {
                if (activeThread != null) {
                    val thread = activeThread!!
                    val threadMsgs by observeThreadMessages(thread.id)
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val threadRequests = remember(paymentRequests, thread.userId) {
                        paymentRequests.filter { it.userId == thread.userId }
                    }
                    LaunchedEffect(thread.id) { onMarkThreadReadByAdmin(thread.id) }
                    AdminThreadDetailPane(
                        thread = thread,
                        messages = threadMsgs,
                        requests = threadRequests,
                        onBackToList = { activeThread = null },
                        onApprove = onApproveRequest,
                        onReject = { rejectTarget = it },
                        onSendReply = { body -> onSendAdminReply(thread.id, thread.userId, body) },
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item {
                            Text("طلبات الدفع بانتظار القرار ($pendingCount)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(paymentRequests.filter { it.status == PaymentStatus.PENDING_REVIEW.code }, key = { it.id }) { req ->
                            AdminPaymentRequestCard(
                                req = req,
                                onApprove = { onApproveRequest(req.id) },
                                onReject = { rejectTarget = req },
                            )
                        }
                        item {
                            Spacer(Modifier.height(6.dp))
                            Text("غرف المستخدمين الخاصة (${chatThreads.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(chatThreads, key = { it.id }) { thread ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { activeThread = thread }
                                    .testTag("admin_thread_${thread.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(thread.userName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            thread.lastMessageText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (thread.unreadByAdmin > 0) {
                                        Surface(shape = RoundedCornerShape(999.dp), color = NubianGold) {
                                            Text(
                                                "${thread.unreadByAdmin}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text(
                        "إعدادات التسعير المعتمدة (SDG) — قابلة للتعديل",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(plans, key = { it.id }) { plan ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plan.nameAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    formatSdg(plan.priceSdg),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NileEmerald,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            OutlinedButton(
                                onClick = { editPlanTarget = plan },
                                modifier = Modifier.testTag("edit_plan_${plan.id}"),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تعديل")
                            }
                        }
                    }
                }
            }

            2 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { Text("البلاغات المفتوحة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                items(reports, key = { it.id }) { rep ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(rep.listingTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("السبب: ${rep.reasonAr} • الحالة: ${rep.status}", style = MaterialTheme.typography.bodySmall)
                            if (rep.status == "open") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onResolveReport(rep.id, "resolved") }) { Text("اعتماد الإغلاق") }
                                    OutlinedButton(onClick = { onModerateListing(rep.listingId, ListingStatus.REJECTED) }) { Text("إيقاف الإعلان") }
                                }
                            }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("المستخدمون والصلاحيات (RBAC)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                items(users, key = { it.id }) { u ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${u.fullName} — ${roleLabelAr(u.role)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "صلاحيات: ${u.permissionsCsv.ifBlank { "مستخدم عادي" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item {
                    Text("الإعلانات (${listings.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            3 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("سجل التدقيق (Append-Only)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = onExportAuditCsv) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تصدير CSV")
                        }
                    }
                }
                items(auditLogs, key = { it.id }) { log ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(log.action, style = MaterialTheme.typography.labelMedium, color = NileEmerald, fontWeight = FontWeight.Bold)
                                Text(formatDateTimeArabic(log.createdAt), style = MaterialTheme.typography.labelSmall)
                            }
                            Text(log.detailsAr, style = MaterialTheme.typography.bodySmall)
                            Text("المنفّذ: ${log.actorName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("حدود التشغيل", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                items(settings, key = { it.key }) { setting ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(setting.labelAr, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onUpdateSetting(setting, setting.valueInt - 1) }) { Text("-") }
                                Text("${setting.valueInt}", fontWeight = FontWeight.Bold)
                                TextButton(onClick = { onUpdateSetting(setting, setting.valueInt + 1) }) { Text("+") }
                            }
                        }
                    }
                }
            }
        }
    }

    rejectTarget?.let { target ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = { Text("رفض الطلب مع ذكر السبب") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("سبب الرفض (5 أحرف على الأقل)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectRequest(target.id, reason)
                        rejectTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRejected),
                ) {
                    Text("تأكيد الرفض")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) { Text("إلغاء") }
            },
        )
    }

    editPlanTarget?.let { plan ->
        var priceText by remember { mutableStateOf(plan.priceSdg.toString()) }
        AlertDialog(
            onDismissRequest = { editPlanTarget = null },
            title = { Text("تعديل سعر ${plan.nameAr}") },
            text = {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { c -> c.isDigit() } },
                    label = { Text("السعر الجديد (SDG)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = priceText.toLongOrNull() ?: 0L
                        if (parsed > 0) {
                            onUpdatePlanPrice(plan, parsed)
                            editPlanTarget = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NileEmerald),
                ) {
                    Text("حفظ السعر")
                }
            },
            dismissButton = {
                TextButton(onClick = { editPlanTarget = null }) { Text("إلغاء") }
            },
        )
    }
}

@Composable
private fun AdminKpiCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun AdminPaymentRequestCard(
    req: PaymentRequestEntity,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(req.userName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                PaymentStatusChip(status = req.status)
            }
            Text("${req.planNameAr} • ${formatSdg(req.amountSdg)}", style = MaterialTheme.typography.bodyMedium, color = NileEmerald)
            Text("القناة: ${req.paymentChannel} • مرجع: ${req.referenceNumber}", style = MaterialTheme.typography.bodySmall)
            if (req.status == PaymentStatus.PENDING_REVIEW.code) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = StatusApproved),
                        modifier = Modifier.weight(1f).testTag("admin_approve_${req.id}"),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("قبول وتفعيل")
                    }
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(1f).testTag("admin_reject_${req.id}"),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = StatusRejected, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("رفض", color = StatusRejected)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminThreadDetailPane(
    thread: ChatThreadEntity,
    messages: List<ChatMessageEntity>,
    requests: List<PaymentRequestEntity>,
    onBackToList: () -> Unit,
    onApprove: (String) -> Unit,
    onReject: (PaymentRequestEntity) -> Unit,
    onSendReply: (String) -> Unit,
) {
    var reply by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("غرفة: ${thread.userName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            TextButton(onClick = onBackToList) { Text("كل الغرف") }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(requests.filter { it.status == PaymentStatus.PENDING_REVIEW.code }, key = { "req_${it.id}" }) { req ->
                AdminPaymentRequestCard(
                    req = req,
                    onApprove = { onApprove(req.id) },
                    onReject = { onReject(req) },
                )
            }
            items(messages, key = { it.id }) { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (msg.senderRole == "user") MaterialTheme.colorScheme.surface else NileEmerald.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(msg.body, style = MaterialTheme.typography.bodySmall)
                        Text(
                            formatDateTimeArabic(msg.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = reply,
                    onValueChange = { reply = it },
                    placeholder = { Text("رد الإدارة داخل غرفة المستخدم…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    if (reply.isNotBlank()) {
                        onSendReply(reply)
                        reply = ""
                    }
                }) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = NileEmerald)
                }
            }
        }
    }
}
