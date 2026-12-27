package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.ChatMessageEntity
import com.example.data.db.ChatThreadEntity
import com.example.data.db.ListingEntity
import com.example.data.db.PaymentRequestEntity
import com.example.data.db.SubscriptionEntity
import com.example.data.db.SubscriptionPlanEntity
import com.example.data.model.PaymentChannel
import com.example.data.model.PaymentStatus
import com.example.data.model.PlanKind
import com.example.data.model.formatDateTimeArabic
import com.example.data.model.formatSdg
import com.example.data.util.CompressedImageResult
import com.example.ui.components.DalalSubTopBar
import com.example.ui.components.PaymentStatusChip
import com.example.ui.theme.NileEmerald
import com.example.ui.theme.NubianGold
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusRejected
import com.example.ui.theme.StatusRejectedBg
import kotlinx.coroutines.launch

@Composable
fun PlansScreen(
    plans: List<SubscriptionPlanEntity>,
    activeSubscriptions: List<SubscriptionEntity>,
    targetListingId: String?,
    onBack: () -> Unit,
    onSelectPlanForChat: (SubscriptionPlanEntity) -> Unit,
) {
    BackHandler(onBack = onBack)

    val subscriptions = plans.filter { it.kind == PlanKind.SUBSCRIPTION.code }
    val boosts = plans.filter { it.kind != PlanKind.SUBSCRIPTION.code }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "الباقات والتمييز (SDG)",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = NileEmerald.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, NileEmerald.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "دردشة اشتراك خاصة",
                            tint = NileEmerald,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "تفعيل مباشر عبر دردشة الاشتراك الخاصة",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "لا توجد محفظة أو روابط واتساب. اختر الباقة لرفع الإيصال ومتابعة الحالة داخل غرفتك الخاصة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (activeSubscriptions.isNotEmpty()) {
                item {
                    val active = activeSubscriptions.first()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StatusApprovedBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusApproved)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    "اشتراكك الحالي: ${active.planNameAr}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StatusApproved,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "ينتهي في: ${formatDateTimeArabic(active.expiresAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusApproved,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "باقات الاشتراك",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            items(subscriptions, key = { it.id }) { plan ->
                PlanItemCard(
                    plan = plan,
                    ctaText = "طلب عبر دردشة الاشتراك",
                    onClick = { onSelectPlanForChat(plan) },
                )
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "خدمات التمييز والرفع",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (targetListingId != null) {
                    Text(
                        "الإعلان المحدد: $targetListingId",
                        style = MaterialTheme.typography.bodySmall,
                        color = NileEmerald,
                    )
                }
            }

            items(boosts, key = { it.id }) { plan ->
                PlanItemCard(
                    plan = plan,
                    ctaText = "رفع إيصال للخدمة",
                    onClick = { onSelectPlanForChat(plan) },
                )
            }
        }
    }
}

@Composable
private fun PlanItemCard(
    plan: SubscriptionPlanEntity,
    ctaText: String,
    onClick: () -> Unit,
) {
    val icon = when (plan.kind) {
        PlanKind.FEATURED.code -> Icons.Filled.Star
        PlanKind.BUMP.code -> Icons.Filled.ArrowUpward
        else -> Icons.Filled.WorkspacePremium
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(icon, contentDescription = null, tint = NubianGold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        plan.nameAr,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    formatSdg(plan.priceSdg),
                    style = MaterialTheme.typography.titleMedium,
                    color = NileEmerald,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                plan.descriptionAr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = NileEmerald),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("select_plan_${plan.id}"),
            ) {
                Text(ctaText)
            }
        }
    }
}

@Composable
fun PrivateSubscriptionChatScreen(
    currentUserName: String,
    thread: ChatThreadEntity?,
    messages: List<ChatMessageEntity>,
    myPayments: List<PaymentRequestEntity>,
    plans: List<SubscriptionPlanEntity>,
    myListings: List<ListingEntity>,
    preselectedPlanId: String?,
    targetListingId: String?,
    onBack: () -> Unit,
    onCompressPhoto: suspend (Uri) -> CompressedImageResult?,
    onSubmitPaymentRequest: (
        planId: String,
        channel: PaymentChannel,
        referenceNumber: String,
        amountSdg: Long,
        receiptKey: String,
        receiptSha256: String,
        targetListingId: String?,
        onDone: () -> Unit,
    ) -> Unit,
    onSendMessage: (String) -> Unit,
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()

    var showReceiptForm by remember { mutableStateOf(preselectedPlanId != null || messages.isEmpty()) }
    var selectedPlanId by remember(preselectedPlanId, plans) {
        mutableStateOf(preselectedPlanId ?: plans.firstOrNull()?.id.orEmpty())
    }
    var selectedChannel by remember { mutableStateOf(PaymentChannel.BANK_OF_KHARTOUM) }
    var selectedListingId by remember(targetListingId) { mutableStateOf(targetListingId ?: myListings.firstOrNull()?.id) }
    val selectedPlan = plans.firstOrNull { it.id == selectedPlanId }
    var amountText by remember(selectedPlanId) {
        mutableStateOf((selectedPlan?.priceSdg ?: 0L).takeIf { it > 0 }?.toString().orEmpty())
    }
    var referenceText by remember { mutableStateOf("") }
    var receiptKey by remember { mutableStateOf("") }
    var receiptHash by remember { mutableStateOf("") }
    var receiptLabel by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    var noteInput by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = onCompressPhoto(uri)
                if (compressed != null) {
                    receiptKey = compressed.localPath
                    receiptHash = compressed.sha256Short
                    receiptLabel = "تم ضغط الإيصال (${compressed.compressedSizeKb} KB)"
                    formError = null
                } else {
                    formError = "تعذر ضغط صورة الإيصال. حاول بصورة أخرى."
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "دردشة الاشتراك والإشعارات",
            subtitle = "غرفة خاصة معزولة • $currentUserName",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = NileEmerald, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "هذه الغرفة خاصة بك وحدك ولا تظهر لأي مستخدم آخر.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { showReceiptForm = !showReceiptForm },
                            modifier = Modifier.testTag("toggle_receipt_form_button"),
                        ) {
                            Text(if (showReceiptForm) "إخفاء النموذج" else "رفع إيصال")
                        }
                    }
                }
            }

            if (showReceiptForm) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, NileEmerald.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                "إرسال إيصال اشتراك أو تمييز",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "لا توجد أرقام حسابات مضافة مسبقاً. اختر القناة وأدخل رقم المرجع والمبلغ ثم أرفق صورة الإيصال.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Text("الباقة / الخدمة:", style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(plans, key = { it.id }) { plan ->
                                    FilterChip(
                                        selected = selectedPlanId == plan.id,
                                        onClick = {
                                            selectedPlanId = plan.id
                                            amountText = plan.priceSdg.toString()
                                        },
                                        label = { Text("${plan.nameAr} • ${formatSdg(plan.priceSdg)}") },
                                    )
                                }
                            }

                            if (selectedPlan != null && selectedPlan.kind != PlanKind.SUBSCRIPTION.code && myListings.isNotEmpty()) {
                                Text("الإعلان المستهدف:", style = MaterialTheme.typography.labelLarge)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(myListings, key = { it.id }) { listing ->
                                        FilterChip(
                                            selected = selectedListingId == listing.id,
                                            onClick = { selectedListingId = listing.id },
                                            label = { Text(listing.title.take(24)) },
                                        )
                                    }
                                }
                            }

                            Text("قناة الدفع المعتمدة:", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PaymentChannel.entries.forEach { ch ->
                                    FilterChip(
                                        selected = selectedChannel == ch,
                                        onClick = { selectedChannel = ch },
                                        label = { Text(ch.labelAr) },
                                        modifier = Modifier.testTag("channel_${ch.name.lowercase()}"),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = referenceText,
                                onValueChange = {
                                    referenceText = it
                                    formError = null
                                },
                                label = { Text("رقم المرجع (Reference Number)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reference_number_input"),
                            )

                            OutlinedTextField(
                                value = amountText,
                                onValueChange = {
                                    amountText = it.filter { c -> c.isDigit() }
                                    formError = null
                                },
                                label = { Text("المبلغ (SDG)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("amount_sdg_input"),
                            )

                            OutlinedButton(
                                onClick = {
                                    picker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pick_receipt_photo_button"),
                            ) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(receiptLabel.ifBlank { "إرفاق صورة الإيصال (بدون صلاحية تخزين)" })
                            }

                            if (formError != null) {
                                Text(
                                    formError!!,
                                    color = StatusRejected,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }

                            Button(
                                onClick = {
                                    val amount = amountText.toLongOrNull() ?: 0L
                                    if (referenceText.trim().length < 4) {
                                        formError = "أدخل رقم مرجع صحيح (4 خانات على الأقل)."
                                        return@Button
                                    }
                                    if (amount <= 0L) {
                                        formError = "أدخل مبلغاً صحيحاً بعملة SDG."
                                        return@Button
                                    }
                                    if (receiptKey.isBlank()) {
                                        formError = "يرجى إرفاق صورة الإيصال قبل الإرسال."
                                        return@Button
                                    }
                                    onSubmitPaymentRequest(
                                        selectedPlanId,
                                        selectedChannel,
                                        referenceText.trim(),
                                        amount,
                                        receiptKey,
                                        receiptHash,
                                        if (selectedPlan?.kind != PlanKind.SUBSCRIPTION.code) selectedListingId else null,
                                    ) {
                                        referenceText = ""
                                        receiptKey = ""
                                        receiptHash = ""
                                        receiptLabel = ""
                                        showReceiptForm = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NileEmerald),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("submit_payment_request_button"),
                            ) {
                                Text("إرسال الطلب داخل غرفتي الخاصة")
                            }
                        }
                    }
                }
            }

            if (myPayments.isNotEmpty()) {
                item {
                    Text(
                        "حالة طلباتي الأخيرة (${myPayments.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(myPayments.take(3), key = { it.id }) { req ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(req.planNameAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${req.paymentChannel} • مرجع ${req.referenceNumber} • ${formatSdg(req.amountSdg)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            PaymentStatusChip(status = req.status)
                        }
                    }
                }
            }

            item {
                Text(
                    "سجل الدردشة والإشعارات${if (thread != null) " (${messages.size})" else ""}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            items(messages, key = { it.id }) { msg ->
                PrivateChatMessageBubble(msg = msg)
            }
        }

        Surface(
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    placeholder = { Text("اكتب رسالة أو استفسار لإدارة الاشتراك…") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("subscription_chat_input"),
                )
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        if (noteInput.isNotBlank()) {
                            onSendMessage(noteInput)
                            noteInput = ""
                        }
                    },
                    modifier = Modifier.testTag("subscription_chat_send_button"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "إرسال",
                        tint = NileEmerald,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivateChatMessageBubble(msg: ChatMessageEntity) {
    val isUser = msg.senderRole == "user"
    val bg = when (msg.statusBadge) {
        PaymentStatus.APPROVED.code -> StatusApprovedBg
        PaymentStatus.REJECTED.code -> StatusRejectedBg
        PaymentStatus.PENDING_REVIEW.code -> StatusPendingBg
        else -> if (isUser) NileEmerald.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
    }
    val border = when (msg.statusBadge) {
        PaymentStatus.APPROVED.code -> StatusApproved.copy(alpha = 0.35f)
        PaymentStatus.REJECTED.code -> StatusRejected.copy(alpha = 0.35f)
        PaymentStatus.PENDING_REVIEW.code -> StatusPending.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bg,
            border = BorderStroke(1.dp, border),
            modifier = Modifier.fillMaxWidth(0.92f),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val label = when (msg.senderRole) {
                            "user" -> "أنت"
                            "admin" -> "فريق الإدارة"
                            else -> "إشعار نظام"
                        }
                        Icon(
                            imageVector = if (msg.senderRole == "system") Icons.Filled.MarkChatRead else Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    if (msg.statusBadge != null) {
                        PaymentStatusChip(status = msg.statusBadge)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(msg.body, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "${formatDateTimeArabic(msg.createdAt)} • dedup: ${msg.dedupKey.take(26)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
