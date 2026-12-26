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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.CategoryEntity
import com.example.data.db.ListingEntity
import com.example.data.db.UserEntity
import com.example.data.db.WalletEntity
import com.example.data.model.ListingStatus
import com.example.data.model.formatSdg
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FeaturedShowcaseCard
import com.example.ui.components.ListingFeedCard
import com.example.ui.components.ListingMedia
import com.example.ui.components.SouqiBrandEmblem
import com.example.ui.components.SouqiBrandFooter
import com.example.ui.components.categoryIcon
import com.example.ui.components.roleIcon
import com.example.ui.components.roleLabelAr
import com.example.ui.theme.NileEmerald
import com.example.ui.theme.NileEmeraldDark
import com.example.ui.theme.NubianGold

@Composable
fun HomeScreen(
    currentUser: UserEntity?,
    wallet: WalletEntity?,
    categories: List<CategoryEntity>,
    listings: List<ListingEntity>,
    selectedState: String,
    lowDataMode: Boolean,
    pendingReceiptsCount: Int,
    onSelectState: (String) -> Unit,
    onOpenSearch: (String?, String) -> Unit,
    onOpenListing: (String) -> Unit,
    onOpenRoleSheet: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenPackages: () -> Unit,
    onOpenAdmin: () -> Unit,
    onToggleLowData: () -> Unit,
) {
    val states = remember {
        listOf("كل السودان", "الخرطوم", "البحر الأحمر", "الجزيرة", "نهر النيل", "كسلا", "شمال كردفان", "الشمالية")
    }
    val mainCategories = remember(categories) { categories.filter { it.parentId == null } }
    val activeListings = remember(listings, selectedState) {
        listings.filter {
            it.status == ListingStatus.ACTIVE.code &&
                (selectedState == "كل السودان" || it.stateAr == selectedState)
        }
    }
    val featuredListings = remember(activeListings) {
        activeListings.filter { it.isFeatured || it.isPinned }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        // Brand Header + Role Switcher + Wallet Pill
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SouqiBrandEmblem(size = 42.dp, cornerRadius = 11.dp)
                    Column {
                        Text(
                            text = "سوقي في جيبي",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                        Text(
                            text = "سوقي • SOUQI FI JEEBI",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (wallet != null && currentUser?.role != "guest") {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .testTag("home_wallet_pill")
                                .clickable(onClick = onOpenWallet),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalanceWallet,
                                    contentDescription = "المحفظة",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = formatSdg(wallet.balanceCached),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .testTag("switch_role_button")
                            .clickable(onClick = onOpenRoleSheet),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = roleIcon(currentUser?.role ?: "user"),
                                contentDescription = "تبديل الدور",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = roleLabelAr(currentUser?.role ?: "user"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Hero Banner (Sponsored / Sudanese Marketplace Identity)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .aspectRatio(16f / 8.2f)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenPackages),
            ) {
                ListingMedia(
                    coverKey = "img_hero_souq",
                    contentDescription = "سوقي في جيبي — السوق السوداني",
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    NileEmeraldDark.copy(alpha = 0.88f),
                                    NileEmerald.copy(alpha = 0.62f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                        .fillMaxWidth(0.72f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Surface(
                        color = NubianGold,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = "رعاية • محفظة بنكك الآمنة",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        text = "أعلن بذكاء وميّز متجرك في كل السودان",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                    )
                    Text(
                        text = "ضغط تلقائي للصور للشبكات الضعيفة • حفظ المسودات محلياً",
                        color = Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Search Bar
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("home_search_bar")
                    .clickable { onOpenSearch(null, "") },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "بحث",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "ابحث عن سيارات، طاقة شمسية، عقارات، موبايلات...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "فلترة",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Low-Data indicator + Pending Finance banner for Admin
        if (currentUser?.role == "admin" && pendingReceiptsCount > 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NubianGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, NubianGold.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable(onClick = onOpenAdmin),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "لديك $pendingReceiptsCount إيصالات بنكك/فوري بانتظار المراجعة المالية",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "مراجعة",
                            style = MaterialTheme.typography.labelLarge,
                            color = NubianGold,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        // Sudanese States Horizontal Picker
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(states) { st ->
                    val isSelected = st == selectedState
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectState(st) },
                        label = {
                            Text(
                                text = st,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        },
                        leadingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Low-Data Mode Toggle Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SignalCellularAlt,
                        contentDescription = null,
                        tint = if (lowDataMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (lowDataMode) "وضع الشبكة الضعيفة مفعّل (صور مضغوطة)" else "جودة الصور العادية",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onToggleLowData) {
                    Text(text = if (lowDataMode) "تبديل" else "تفعيل", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Main Categories Strip
        item {
            Text(
                text = "الأقسام الرئيسية",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(mainCategories) { cat ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenSearch(cat.id, "") }
                            .padding(vertical = 6.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.size(54.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = categoryIcon(cat.iconKey),
                                    contentDescription = cat.nameAr,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = cat.nameAr.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Featured Carousel
        if (featuredListings.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = NubianGold,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "إعلانات مميزة ومثبّتة",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    TextButton(onClick = onOpenPackages) {
                        Text("ميّز إعلانك", style = MaterialTheme.typography.labelMedium)
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(featuredListings, key = { "feat_${it.id}" }) { listing ->
                        FeaturedShowcaseCard(
                            listing = listing,
                            onClick = { onOpenListing(listing.id) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }

        // Latest Feed Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "أحدث الإعلانات في $selectedState",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "${activeListings.size} إعلان",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (activeListings.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.LocationOn,
                    title = "لا توجد إعلانات في هذه الولاية حالياً",
                    subtitle = "اختر «كل السودان» أو أضف أول إعلان في $selectedState.",
                )
            }
        } else {
            items(activeListings, key = { it.id }) { listing ->
                ListingFeedCard(
                    listing = listing,
                    onClick = { onOpenListing(listing.id) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                )
            }
        }
        item {
            SouqiBrandFooter()
        }
    }
}
