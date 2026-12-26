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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.CategoryEntity
import com.example.data.db.ListingEntity
import com.example.data.model.ListingStatus
import com.example.ui.components.DalalSubTopBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ListingFeedCard
import com.example.ui.components.categoryIcon

@Composable
fun CategoriesScreen(
    categories: List<CategoryEntity>,
    listings: List<ListingEntity>,
    onSelectCategory: (String) -> Unit,
    onOpenSearch: () -> Unit,
) {
    val mainCats = remember(categories) { categories.filter { it.parentId == null } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "الأقسام والتصنيفات",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "تصفح الأقسام الرئيسية والفرعية أو ابحث في كل الولايات.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSearch),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = "بحث", tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "ابحث بالاسم أو المدينة أو الحي...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        items(mainCats, key = { it.id }) { main ->
            val subs = categories.filter { it.parentId == main.id }
            val count = listings.count {
                it.categoryId == main.id && it.status == ListingStatus.ACTIVE.code
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectCategory(main.id) },
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(46.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = categoryIcon(main.iconKey),
                                    contentDescription = main.nameAr,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(main.nameAr, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "$count إعلان نشط",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (subs.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(subs) { sub ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable { onSelectCategory(main.id) },
                                ) {
                                    Text(
                                        text = sub.nameAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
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
fun SearchResultsScreen(
    categories: List<CategoryEntity>,
    listings: List<ListingEntity>,
    initialCategoryId: String?,
    initialQuery: String,
    onOpenListing: (String) -> Unit,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf(initialQuery) }
    var selectedCatId by remember { mutableStateOf(initialCategoryId) }
    var selectedState by remember { mutableStateOf("كل السودان") }
    var sortMode by remember { mutableStateOf("bumped") } // bumped | price_asc | price_desc

    val mainCats = remember(categories) { categories.filter { it.parentId == null } }
    val states = remember { listOf("كل السودان", "الخرطوم", "البحر الأحمر", "الجزيرة", "نهر النيل", "كسلا") }

    val filtered = remember(listings, query, selectedCatId, selectedState, sortMode) {
        listings.filter { item ->
            item.status == ListingStatus.ACTIVE.code &&
                (selectedCatId == null || item.categoryId == selectedCatId) &&
                (selectedState == "كل السودان" || item.stateAr == selectedState) &&
                (query.isBlank() ||
                    item.title.contains(query, ignoreCase = true) ||
                    item.cityAr.contains(query, ignoreCase = true) ||
                    item.neighborhoodAr.contains(query, ignoreCase = true) ||
                    item.description.contains(query, ignoreCase = true))
        }.let { list ->
            when (sortMode) {
                "price_asc" -> list.sortedBy { it.priceSdg }
                "price_desc" -> list.sortedByDescending { it.priceSdg }
                else -> list.sortedWith(compareByDescending<ListingEntity> { it.isPinned }.thenByDescending { it.isFeatured }.thenByDescending { it.bumpedAt })
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = "نتائج البحث والفلترة",
            subtitle = "${filtered.size} إعلان مطابق",
            onBack = onBack,
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("ابحث بالعنوان، الولاية، أو الحي...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "مسح")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input"),
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCatId == null,
                            onClick = { selectedCatId = null },
                            label = { Text("الكل") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                    items(mainCats) { cat ->
                        FilterChip(
                            selected = selectedCatId == cat.id,
                            onClick = { selectedCatId = if (selectedCatId == cat.id) null else cat.id },
                            label = { Text(cat.nameAr.substringBefore(" ")) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(states) { st ->
                        FilterChip(
                            selected = selectedState == st,
                            onClick = { selectedState = st },
                            label = { Text(st) },
                        )
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        listOf(
                            "bumped" to "الأحدث رفعاً",
                            "price_asc" to "الأقل سعراً",
                            "price_desc" to "الأعلى سعراً",
                        ),
                    ) { (key, label) ->
                        FilterChip(
                            selected = sortMode == key,
                            onClick = { sortMode = key },
                            label = { Text(label) },
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.Search,
                        title = "لا توجد نتائج مطابقة",
                        subtitle = "جرّب إزالة بعض الفلاتر أو البحث بكلمة أقصر.",
                    )
                }
            } else {
                items(filtered, key = { it.id }) { listing ->
                    ListingFeedCard(
                        listing = listing,
                        onClick = { onOpenListing(listing.id) },
                    )
                }
            }
        }
    }
}
