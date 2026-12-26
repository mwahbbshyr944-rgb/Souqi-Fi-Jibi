package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.ListingEntity
import com.example.data.db.PackageEntity
import com.example.data.db.PaymentRequestEntity
import com.example.data.db.UserSubscriptionEntity
import com.example.data.db.WalletEntity
import com.example.data.db.WalletLedgerEntity
import com.example.data.model.PackageType
import com.example.data.model.PaymentStatus
import com.example.data.model.formatDateTimeArabic
import com.example.data.model.formatSdg
import com.example.data.util.CompressedImageResult
import com.example.data.util.ImageCompressor
import com.example.ui.components.DalalSubTopBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ListingMedia
import com.example.ui.components.PaymentStatusChip
import com.example.ui.theme.BankakRed
import com.example.ui.theme.NileEmerald
import com.example.ui.theme.NileEmeraldDark
import com.example.ui.theme.NubianGold
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusRejected
import com.example.ui.theme.StatusRejectedBg
import kotlinx.coroutines.launch

@Composable
fun WalletScreen(
    wallet: WalletEntity?,
    ledger: List<WalletLedgerEntity>,
    payments: List<PaymentRequestEntity>,
    subscriptions: List<UserSubscriptionEntity>,
    onBack: () -> Unit,
    onOpenTopUp: () -> Unit,
    onOpenPackages: () -> Unit,
    onOpenReceiptDetail: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "المحفظة الإلكترونية",
            subtitle = "Wallet-First • العملة الرسمية: SDG",
            onBack = onBack,
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Balance Card
            item {
                Surface(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.background(Brush.linearGradient(listOf(NileEmeraldDark, NileEmerald)))) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("الرصيد المتاح للاستخدام (balance_cached)", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                            Text(
                                text = formatSdg(wallet?.balanceCached ?: 0L),
                                style = MaterialTheme.typography.displaySmall,
                                color = Color.White,
                            )
                            val pendingTotal = payments.filter { it.status == PaymentStatus.PENDING_REVIEW.code }.sumOf { it.amountSdg }
                            if (pendingTotal > 0) {
                                Surface(color = StatusPendingBg, shape = RoundedCornerShape(10.dp)) {
                                    Text(
                                        text = "طلبات قيد المراجعة (غير مضافة بعد): ${formatSdg(pendingTotal)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusPending,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                                Button(
                                    onClick = onOpenTopUp,
                                    colors = ButtonDefaults.buttonColors(containerColor = NubianGold),
                                    modifier = Modifier.weight(1f).testTag("wallet_topup_button"),
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("شحن عبر بنكك")
                                }
                                OutlinedButton(
                                    onClick = onOpenPackages,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("الباقات")
                                }
                            }
                        }
                    }
                }
            }

            if (subscriptions.isNotEmpty()) {
                item {
                    Text("اشتراكات المتجر النشطة", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    subscriptions.take(2).forEach { sub ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(sub.packageNameAr, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "حد الإعلانات النشطة: ${sub.maxActiveListings} • حد الصور: ${sub.maxImagesPerListing} • ينتهي: ${formatDateTimeArabic(sub.endsAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }

            // Recent Payment Requests
            item { Text("إيصالات الشحن والتحويل البنكي", style = MaterialTheme.typography.titleLarge) }
            if (payments.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.ReceiptLong,
                        title = "لا توجد إيصالات شحن",
                        subtitle = "ارفع إيصال بنكك أو فوري ليتم مراجعته وإضافته لمحفظتك.",
                    )
                }
            } else {
                items(payments, key = { it.id }) { req ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenReceiptDetail(req.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(req.bankName, style = MaterialTheme.typography.titleSmall)
                                Text("مرجع: ${req.referenceCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                PaymentStatusChip(req.status)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatSdg(req.approvedAmountSdg ?: req.amountSdg),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = formatDateTimeArabic(req.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Append-Only Ledger
            item {
                Spacer(Modifier.height(4.dp))
                Text("كشف حركات المحفظة (wallet_ledger • Append-Only)", style = MaterialTheme.typography.titleLarge)
            }
            if (ledger.isEmpty()) {
                item {
                    Text(
                        text = "لا توجد حركات مسجّلة حتى الآن.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(ledger, key = { it.id }) { entry ->
                    val isCredit = entry.direction == "credit"
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                color = if (isCredit) StatusApprovedBg else StatusRejectedBg,
                                shape = CircleShape,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isCredit) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                        contentDescription = null,
                                        tint = if (isCredit) StatusApproved else StatusRejected,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.descriptionAr, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "الرصيد بعد العملية: ${formatSdg(entry.balanceAfter)} • ${formatDateTimeArabic(entry.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = (if (isCredit) "+" else "-") + formatSdg(entry.amountSdg),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isCredit) StatusApproved else StatusRejected,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TopUpReceiptScreen(
    onBack: () -> Unit,
    onCompressPhoto: suspend (android.net.Uri) -> CompressedImageResult?,
    onSubmit: (
        bankName: String,
        accountHint: String,
        referenceCode: String,
        amountSdg: Long,
        receiptUriOrKey: String,
        receiptHash: String,
    ) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val banks = remember { listOf("بنكك (بنك الخرطوم)", "فوري (بنك فيصل)", "أمان (بنك النيلين)", "أوكاش") }
    var bankName by remember { mutableStateOf(banks.first()) }
    var amountText by remember { mutableStateOf("100000") }
    var referenceCode by remember { mutableStateOf("") }
    var accountHint by remember { mutableStateOf("") }
    var compressedReceipt by remember { mutableStateOf<CompressedImageResult?>(null) }
    var compressing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                compressing = true
                compressedReceipt = onCompressPhoto(uri)
                compressing = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "شحن المحفظة بإيصال محلي",
            subtitle = "بنكك / فوري • منع التكرار التلقائي",
            onBack = onBack,
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BankakRed.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, BankakRed.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("بيانات حساب التحويل الرسمي (سوقي في جيبي)", style = MaterialTheme.typography.titleSmall, color = BankakRed)
                        Text("بنك الخرطوم (بنكك): 4812095 — باسم شركة سوقي في جيبي للتجارة الرقمية", style = MaterialTheme.typography.bodyMedium)
                        Text("ملاحظة مهمة: لا يُعتبر الإيصال «مدفوعاً» ولا يُشحن الرصيد إلا بعد اعتماد الإدارة المالية.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Text("اختر القناة البنكية", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(banks) { b ->
                        FilterChip(selected = bankName == b, onClick = { bankName = b }, label = { Text(b) })
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { v -> amountText = v.filter { it.isDigit() } },
                    label = { Text("المبلغ المحوّل (SDG)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("topup_amount_input"),
                )
            }
            item {
                OutlinedTextField(
                    value = referenceCode,
                    onValueChange = { referenceCode = it.uppercase() },
                    label = { Text("رقم العملية / المرجع الفريد (reference_code)") },
                    placeholder = { Text("مثال: BNK-2026-99412") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("topup_ref_input"),
                )
            }
            item {
                OutlinedTextField(
                    value = accountHint,
                    onValueChange = { accountHint = it },
                    label = { Text("اسم المحوّل أو آخر 4 أرقام من الحساب") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(
                        when {
                            compressing -> "جاري ضغط صورة الإيصال..."
                            compressedReceipt != null -> "تم إرفاق الإيصال (${compressedReceipt!!.compressedSizeKb}KB)"
                            else -> "إرفاق صورة إشعار التحويل (اختياري للتجربة)"
                        },
                    )
                }
                if (compressedReceipt != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ListingMedia(
                            coverKey = compressedReceipt!!.localPath,
                            contentDescription = "إيصال بنكك",
                            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)),
                        )
                        Text(
                            text = "SHA-256: ${compressedReceipt!!.sha256Short}\nضغط: ${compressedReceipt!!.originalSizeKb}KB ← ${compressedReceipt!!.compressedSizeKb}KB",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusApproved,
                        )
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        val ref = referenceCode.trim().uppercase()
                        val amount = amountText.toLongOrNull() ?: 0L
                        val hash = compressedReceipt?.sha256Short ?: ImageCompressor.sha256Short("$ref|$amount|$bankName")
                        onSubmit(
                            bankName,
                            accountHint,
                            ref,
                            amount,
                            compressedReceipt?.localPath ?: "receipt_sample_1",
                            hash,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_receipt_button"),
                ) {
                    Text("إرسال للمراجعة المالية (pending_review)")
                }
            }
        }
    }
}

@Composable
fun PaymentReceiptDetailScreen(
    request: PaymentRequestEntity,
    onBack: () -> Unit,
) {
    val isPending = request.status == PaymentStatus.PENDING_REVIEW.code
    val isApproved = request.status == PaymentStatus.APPROVED.code

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "تفاصيل إيصال الشحن",
            subtitle = request.referenceCode,
            onBack = onBack,
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val (bg, fg, icon, heading, note) = when {
                    isPending -> listOf(
                        StatusPendingBg,
                        StatusPending,
                        Icons.Filled.HourglassTop,
                        "قيد المراجعة المالية — لم يُعتمد الدفع بعد",
                        "هذا الطلب لم تتم إضافته لمحفظتك بعد. لا يُعرض «تم الدفع» أثناء حالة pending_review حفاظاً على سلامة السجل المالي.",
                    )
                    isApproved -> listOf(
                        StatusApprovedBg,
                        StatusApproved,
                        Icons.Filled.CheckCircle,
                        "تم الاعتماد وشحن المحفظة",
                        "تم تسجيل قيد credit ذري وتحديث رصيد المحفظة وتوثيق العملية في سجل التدقيق.",
                    )
                    else -> listOf(
                        StatusRejectedBg,
                        StatusRejected,
                        Icons.Filled.ErrorOutline,
                        "تم رفض الإيصال نهائياً",
                        request.rejectionReason ?: "سبب الرفض غير محدد.",
                    )
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = bg as Color,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(icon as androidx.compose.ui.graphics.vector.ImageVector, contentDescription = null, tint = fg as Color)
                            Text(heading as String, style = MaterialTheme.typography.titleMedium, color = fg)
                        }
                        Text(note as String, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DetailRow("القناة البنكية", request.bankName)
                        DetailRow("رقم المرجع الفريد", request.referenceCode)
                        DetailRow("المبلغ المصرّح", formatSdg(request.amountSdg))
                        if (request.approvedAmountSdg != null) {
                            DetailRow("المبلغ المعتمد", formatSdg(request.approvedAmountSdg))
                        }
                        DetailRow("الحساب / المحوّل", request.accountHint)
                        DetailRow("بصمة الصورة SHA-256", request.receiptHash)
                        DetailRow("تاريخ الإرسال", formatDateTimeArabic(request.createdAt))
                        if (request.reviewedBy != null) {
                            DetailRow("تمت المراجعة بواسطة", request.reviewedBy)
                        }
                        if (!request.reviewNote.isNullOrBlank()) {
                            DetailRow("ملاحظة المراجع", request.reviewNote)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun PackagesStoreScreen(
    packages: List<PackageEntity>,
    wallet: WalletEntity?,
    myListings: List<ListingEntity>,
    initialTargetListingId: String?,
    onBack: () -> Unit,
    onOpenTopUp: () -> Unit,
    onPurchase: (packageId: String, targetListingId: String?) -> Unit,
) {
    var selectedListingId by remember { mutableStateOf(initialTargetListingId ?: myListings.firstOrNull()?.id) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "الباقات والتمييز والمتاجر",
            subtitle = "رصيدك الحالي: ${formatSdg(wallet?.balanceCached ?: 0L)}",
            onBack = onBack,
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (myListings.isNotEmpty()) {
                item {
                    Text("اختر الإعلان لباقات الرفع (Bump) والتمييز:", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(myListings) { lst ->
                            FilterChip(
                                selected = selectedListingId == lst.id,
                                onClick = { selectedListingId = lst.id },
                                label = { Text(lst.title.take(18) + if (lst.title.length > 18) "…" else "") },
                            )
                        }
                    }
                }
            }

            items(packages, key = { it.id }) { pkg ->
                val needsListing = pkg.type == PackageType.FEATURED.code || pkg.type == PackageType.BUMP.code
                val canAfford = (wallet?.balanceCached ?: 0L) >= pkg.priceSdg
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (pkg.isPopular) 1.8.dp else 1.dp,
                        color = if (pkg.isPopular) NubianGold else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(pkg.nameAr, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (pkg.isPopular) {
                                Surface(color = NubianGold, shape = RoundedCornerShape(999.dp)) {
                                    Text("الأكثر طلباً", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }
                        }
                        Text(pkg.descriptionAr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(formatSdg(pkg.priceSdg), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                            Text("المدة: ${pkg.durationDays} يوم", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (canAfford) {
                            Button(
                                onClick = { onPurchase(pkg.id, if (needsListing) selectedListingId else null) },
                                colors = if (pkg.isPopular) ButtonDefaults.buttonColors(containerColor = NubianGold) else ButtonDefaults.buttonColors(),
                                modifier = Modifier.fillMaxWidth().testTag("buy_pkg_${pkg.code}"),
                            ) {
                                Text("تفعيل وخصم ذري من المحفظة")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onOpenTopUp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("الرصيد غير كافٍ — اشحن عبر بنكك")
                            }
                        }
                    }
                }
            }
        }
    }
}
