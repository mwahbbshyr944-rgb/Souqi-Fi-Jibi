package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.ListingEntity
import com.example.data.db.UserEntity
import com.example.data.model.ListingStatus
import com.example.ui.components.DalalSubTopBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ListingFeedCard
import com.example.ui.components.ListingStatusChip
import com.example.ui.components.SouqiBrandFooter
import com.example.ui.components.roleIcon
import com.example.ui.components.roleLabelAr
import com.example.ui.theme.NileEmerald
import com.example.ui.theme.NileEmeraldDark
import com.example.ui.theme.NubianGold

@Composable
fun AccountScreen(
    currentUser: UserEntity?,
    activeSubscriptionName: String?,
    pendingReceiptsCount: Int,
    myActiveCount: Int,
    backendStatusText: String,
    onCheckBackendConnection: () -> Unit,
    onOpenRoleSheet: () -> Unit,
    onOpenSubscriptionChat: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenMyListings: () -> Unit,
    onOpenStorefront: () -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenBlueprint: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Profile / Role Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier.background(
                        Brush.linearGradient(listOf(NileEmeraldDark, NileEmerald)),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = CircleShape,
                                modifier = Modifier.size(54.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = roleIcon(currentUser?.role ?: "user"),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = currentUser?.fullName ?: "مستخدم",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                    )
                                    if (currentUser?.storeVerified == true) {
                                        Icon(Icons.Filled.Verified, contentDescription = null, tint = NubianGold, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(
                                    text = "${roleLabelAr(currentUser?.role ?: "user")} • ${currentUser?.stateName ?: "الخرطوم"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).clickable(onClick = onOpenPlans),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("حالة الاشتراك", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                                    Text(
                                        text = activeSubscriptionName ?: "بدون باقة نشطة",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                    )
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).clickable(onClick = onOpenMyListings),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("إعلاناتي النشطة", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                                    Text(
                                        text = "$myActiveCount إعلان",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenRoleSheet,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().testTag("account_switch_role_button"),
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("تبديل الدور لتجربة الصلاحيات (RBAC)")
                        }
                    }
                }
            }
        }

        item { Text("الاشتراكات والتمييز", style = MaterialTheme.typography.titleMedium) }
        item {
            AccountMenuCard(
                icon = Icons.Filled.ChatBubbleOutline,
                title = "دردشة الاشتراك والإشعارات الخاصة",
                subtitle = "غرفة خاصة بك فقط • رفع الإيصال ومتابعة الحالة داخل التطبيق",
                tag = "menu_subscription_chat",
                onClick = onOpenSubscriptionChat,
            )
        }
        item {
            AccountMenuCard(
                icon = Icons.Filled.Star,
                title = "الباقات والتمييز والرفع (SDG)",
                subtitle = "أسبوعي 3,500 • شهري 10,000 • 3 شهور 25,000 • سنوي 80,000",
                tag = "menu_plans",
                onClick = onOpenPlans,
            )
        }

        item { Text("الإعلانات والمتجر", style = MaterialTheme.typography.titleMedium) }
        item {
            AccountMenuCard(
                icon = Icons.Filled.Inventory2,
                title = "إدارة إعلاناتي والمسودات",
                subtitle = "رفع وتجديد (Bump) • تعليم كمباع • المسودات المحلية",
                tag = "menu_my_listings",
                onClick = onOpenMyListings,
            )
        }
        item {
            AccountMenuCard(
                icon = Icons.Filled.Storefront,
                title = "صفحة المتجر الموثّق (Storefront)",
                subtitle = "متجر النيل للطاقة والسيارات • عرض احترافي وتقييمات",
                tag = "menu_storefront",
                onClick = onOpenStorefront,
            )
        }

        item { Text("الإدارة والتدقيق والهندسة", style = MaterialTheme.typography.titleMedium) }
        item {
            AccountMenuCard(
                icon = Icons.Filled.AdminPanelSettings,
                title = "دخول الإدارة ومراجعة الغرف (/admin/login)",
                subtitle = if (pendingReceiptsCount > 0) {
                    "$pendingReceiptsCount طلبات معلّقة • يتطلب تسجيل دخول بصلاحية RBAC"
                } else {
                    "مراجعة الإيصالات والغرف • التسعير • سجل التدقيق"
                },
                badge = if (pendingReceiptsCount > 0) "$pendingReceiptsCount" else null,
                tag = "menu_admin",
                onClick = onOpenAdmin,
            )
        }
        item {
            AccountMenuCard(
                icon = Icons.Filled.Code,
                title = "حالة ربط قاعدة البيانات (PostgreSQL API)",
                subtitle = "$backendStatusText • اضغط لفحص الاتصال",
                tag = "menu_db_health",
                onClick = onCheckBackendConnection,
            )
        }
        item {
            AccountMenuCard(
                icon = Icons.Filled.Code,
                title = "المخطط المعماري والـ SQL والـ API",
                subtitle = "PostgreSQL Migrations + trg_prevent_final_receipt_mutation",
                tag = "menu_blueprint",
                onClick = onOpenBlueprint,
            )
        }
        item {
            SouqiBrandFooter()
        }
    }
}

@Composable
private fun AccountMenuCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (badge != null) {
                Surface(color = NubianGold, shape = CircleShape) {
                    Text(
                        text = badge,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MyListingsScreen(
    listings: List<ListingEntity>,
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
    onBump: (String) -> Unit,
    onPromote: (String) -> Unit,
    onMarkSold: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "إدارة إعلاناتي",
            subtitle = "${listings.size} إعلان ومسودة",
            onBack = onBack,
        )
        if (listings.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Filled.Inventory2,
                title = "لا توجد إعلانات في هذا الحساب",
                subtitle = "أضف إعلانك الأول من تبويب «أضف إعلان» أو احفظ مسودة محلية.",
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(listings, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ListingStatusChip(item.status)
                                Text("${item.viewCount} مشاهدة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            ListingFeedCard(
                                listing = item,
                                onClick = { onOpenListing(item.id) },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onBump(item.id) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("رفع")
                                }
                                Button(
                                    onClick = { onPromote(item.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = NubianGold),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("تمييز")
                                }
                                if (item.status != ListingStatus.SOLD.code) {
                                    OutlinedButton(onClick = { onMarkSold(item.id) }) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StorefrontScreen(
    seller: UserEntity?,
    listings: List<ListingEntity>,
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
) {
    val active = remember(listings) { listings.filter { it.status == ListingStatus.ACTIVE.code } }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "صفحة المتجر",
            subtitle = seller?.storeName ?: seller?.fullName ?: "متجر موثّق",
            onBack = onBack,
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.background(Brush.linearGradient(listOf(NileEmeraldDark, NileEmerald)))) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = seller?.storeName ?: seller?.fullName ?: "متجر",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                )
                                if (seller?.storeVerified == true) {
                                    Icon(Icons.Filled.Verified, contentDescription = "موثّق", tint = NubianGold)
                                }
                            }
                            Text(
                                text = seller?.storeBio ?: "بائع مسجل في سوقي في جيبي (سوقي | SOUQI FI JEEBI).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Text("التقييم: ${seller?.storeRating ?: 4.5} ⭐ (${seller?.storeReviewsCount ?: 12})", color = NubianGold, style = MaterialTheme.typography.labelLarge)
                                Text("${active.size} إعلان نشط", color = Color.White, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
            items(active, key = { it.id }) { listing ->
                ListingFeedCard(listing = listing, onClick = { onOpenListing(listing.id) })
            }
        }
    }
}
