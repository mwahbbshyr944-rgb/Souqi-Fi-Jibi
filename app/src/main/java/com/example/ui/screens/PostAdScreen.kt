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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.AppSettingEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.LocationEntity
import com.example.data.db.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.formatSdg
import com.example.data.repo.DraftImageItem
import com.example.data.util.CompressedImageResult
import com.example.ui.components.ListingMedia
import com.example.ui.theme.NubianGold
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusApprovedBg
import kotlinx.coroutines.launch

@Composable
fun PostAdScreen(
    currentUser: UserEntity?,
    categories: List<CategoryEntity>,
    locations: List<LocationEntity>,
    settings: List<AppSettingEntity>,
    onCompressPhoto: suspend (android.net.Uri) -> CompressedImageResult?,
    onPublish: (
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
        isFeaturedRequest: Boolean,
    ) -> Unit,
    onOpenRoleSheet: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) } // 0: Category, 1: Details & Location, 2: Photos & Compression, 3: Preview
    val mainCats = remember(categories) { categories.filter { it.parentId == null } }

    var selectedCatId by remember { mutableStateOf(mainCats.firstOrNull()?.id ?: "cat_cars") }
    val subCats = remember(categories, selectedCatId) { categories.filter { it.parentId == selectedCatId } }
    var selectedSubName by remember { mutableStateOf("عام") }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var negotiable by remember { mutableStateOf(true) }
    var conditionAr by remember { mutableStateOf("مستعمل - ممتاز") }
    var requestFeatured by remember { mutableStateOf(false) }

    val states = remember(locations) { locations.map { it.stateAr }.distinct() }
    var stateAr by remember { mutableStateOf(states.firstOrNull() ?: "الخرطوم") }
    val cities = remember(locations, stateAr) { locations.filter { it.stateAr == stateAr }.map { it.cityAr }.distinct() }
    var cityAr by remember(stateAr) { mutableStateOf(cities.firstOrNull() ?: "الخرطوم") }
    val hoods = remember(locations, stateAr, cityAr) {
        locations.filter { it.stateAr == stateAr && it.cityAr == cityAr }.map { it.neighborhoodAr }.distinct()
    }
    var neighborhoodAr by remember(cityAr) { mutableStateOf(hoods.firstOrNull() ?: "الرياض") }

    val pickedImages = remember { mutableStateListOf<DraftImageItem>() }
    var compressing by remember { mutableStateOf(false) }

    val maxImages = remember(currentUser, settings, requestFeatured) {
        val map = settings.associate { it.key to it.valueInt }
        when {
            currentUser?.role == UserRole.VERIFIED_STORE.code -> map["img_limit_store"] ?: 15
            requestFeatured -> map["img_limit_featured"] ?: 10
            else -> map["img_limit_user"] ?: 6
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null && pickedImages.size < maxImages) {
            scope.launch {
                compressing = true
                val compressed = onCompressPhoto(uri)
                if (compressed != null) {
                    pickedImages.add(
                        DraftImageItem(
                            uriOrKey = compressed.localPath,
                            originalSizeKb = compressed.originalSizeKb,
                            compressedSizeKb = compressed.compressedSizeKb,
                            isCover = pickedImages.isEmpty(),
                        ),
                    )
                }
                compressing = false
            }
        }
    }

    if (currentUser?.role == UserRole.GUEST.code) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("يجب تسجيل الدخول لنشر إعلان", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "أنت تتصفح الآن بدور زائر. بدّل إلى «مستخدم عادي» أو «متجر موثّق» لتجربة إضافة الإعلانات وضغط الصور.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onOpenRoleSheet) {
                Text("تبديل الدور الآن")
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Header + Stepper
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("إضافة إعلان جديد", style = MaterialTheme.typography.headlineSmall)
                LinearProgressIndicator(
                    progress = { (step + 1) / 4f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    listOf("القسم", "التفاصيل", "الصور", "معاينة").forEachIndexed { i, label ->
                        Text(
                            text = "${i + 1}. $label",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (i == step) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                0 -> {
                    item {
                        Text("اختر القسم الرئيسي", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        mainCats.forEach { cat ->
                            val active = cat.id == selectedCatId
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        selectedCatId = cat.id
                                        selectedSubName = categories.firstOrNull { it.parentId == cat.id }?.nameAr ?: "عام"
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(cat.nameAr, style = MaterialTheme.typography.titleMedium)
                                    if (active) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    if (subCats.isNotEmpty()) {
                        item {
                            Text("القسم الفرعي", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(subCats) { sub ->
                                    FilterChip(
                                        selected = selectedSubName == sub.nameAr,
                                        onClick = { selectedSubName = sub.nameAr },
                                        label = { Text(sub.nameAr) },
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("عنوان الإعلان") },
                            placeholder = { Text("مثال: تويوتا كورولا 2019 خالية من الحوادث") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("post_title_input"),
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { v -> priceText = v.filter { it.isDigit() } },
                            label = { Text("السعر بالجنيه السوداني (SDG)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("post_price_input"),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = negotiable, onCheckedChange = { negotiable = it })
                            Text("السعر قابل للتفاوض", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    item {
                        Text("الحالة", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("جديد بالكرتونة", "مستعمل - كالجديد", "مستعمل - ممتاز", "مستعمل - جيد")) { c ->
                                FilterChip(
                                    selected = conditionAr == c,
                                    onClick = { conditionAr = c },
                                    label = { Text(c) },
                                )
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("الوصف والمواصفات") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        Text("الولاية / المدينة / الحي (السودان)", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(states) { st ->
                                FilterChip(
                                    selected = stateAr == st,
                                    onClick = { stateAr = st },
                                    label = { Text(st) },
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(cities) { ct ->
                                FilterChip(
                                    selected = cityAr == ct,
                                    onClick = { cityAr = ct },
                                    label = { Text(ct) },
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(hoods) { hd ->
                                FilterChip(
                                    selected = neighborhoodAr == hd,
                                    onClick = { neighborhoodAr = hd },
                                    label = { Text(hd) },
                                )
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "حد الصور لدورك الحالي: ${pickedImages.size} / $maxImages صورة",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "يتم ضغط كل صورة محلياً (JPEG 1080px / 72%) قبل الرفع لتوفير باقة الإنترنت في الشبكات الضعيفة.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = requestFeatured, onCheckedChange = { requestFeatured = it })
                            Text("معاينة حد صور الإعلان المميز (حتى 10 صور)")
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = pickedImages.size < maxImages && !compressing,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(if (compressing) "جاري ضغط الصورة تلقائياً..." else "اختيار صورة من الجهاز (ضغط تلقائي)")
                        }
                    }
                    if (pickedImages.isNotEmpty()) {
                        itemsIndexed(pickedImages) { idx, img ->
                            val savedPct = if (img.originalSizeKb > 0) ((img.originalSizeKb - img.compressedSizeKb) * 100 / img.originalSizeKb) else 0
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (img.isCover) 1.5.dp else 1.dp,
                                    color = if (img.isCover) NubianGold else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ListingMedia(
                                        coverKey = img.uriOrKey,
                                        contentDescription = "صورة مرفقة",
                                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (img.isCover) "صورة الغلاف الرئيسية" else "صورة رقم ${idx + 1}",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Surface(color = StatusApprovedBg, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = "${img.originalSizeKb}KB ← ${img.compressedSizeKb}KB (توفير $savedPct%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StatusApproved,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                        if (!img.isCover) {
                                            Text(
                                                text = "تعيين كغلاف",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .clickable {
                                                        val copy = pickedImages.mapIndexed { i, item -> item.copy(isCover = i == idx) }
                                                        pickedImages.clear()
                                                        pickedImages.addAll(copy)
                                                    }
                                                    .padding(top = 4.dp),
                                            )
                                        }
                                    }
                                    IconButton(onClick = { pickedImages.removeAt(idx) }) {
                                        Icon(Icons.Filled.Close, contentDescription = "حذف")
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("معاينة قبل النشر", style = MaterialTheme.typography.titleLarge)
                                Text(title.ifBlank { "بدون عنوان بعد" }, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = formatSdg(priceText.toLongOrNull() ?: 0L) + if (negotiable) " (قابل للتفاوض)" else "",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text("$stateAr • $cityAr • $neighborhoodAr", style = MaterialTheme.typography.bodyMedium)
                                Text("الحالة: $conditionAr • الصور: ${pickedImages.size}", style = MaterialTheme.typography.bodySmall)
                                if (requestFeatured) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Filled.Star, contentDescription = null, tint = NubianGold, modifier = Modifier.size(16.dp))
                                        Text("تم طلب وسم تمييز مبدئي", style = MaterialTheme.typography.labelMedium, color = NubianGold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Wizard Bar
        Surface(tonalElevation = 3.dp, color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (step > 0) {
                    OutlinedButton(onClick = { step -= 1 }, modifier = Modifier.height(48.dp)) {
                        Text("السابق")
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            onPublish(
                                selectedCatId, selectedSubName, title, description,
                                priceText.toLongOrNull() ?: 0L, negotiable, conditionAr,
                                stateAr, cityAr, neighborhoodAr, pickedImages.toList(),
                                true, requestFeatured,
                            )
                        },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("مسودة")
                    }
                }

                if (step < 3) {
                    Button(
                        onClick = { step += 1 },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("التالي")
                    }
                } else {
                    Button(
                        onClick = {
                            onPublish(
                                selectedCatId, selectedSubName, title, description,
                                priceText.toLongOrNull() ?: 0L, negotiable, conditionAr,
                                stateAr, cityAr, neighborhoodAr, pickedImages.toList(),
                                false, requestFeatured,
                            )
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("publish_listing_button"),
                    ) {
                        Text("نشر الإعلان الآن")
                    }
                }
            }
        }
    }
}
