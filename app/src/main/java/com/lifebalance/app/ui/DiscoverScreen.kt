package com.lifebalance.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifebalance.app.model.DiscoverPlace
import com.lifebalance.app.model.DiscoverTaxonomy

@Composable
fun DiscoverScreen(
    places: List<DiscoverPlace>,
    updatedWeek: String,
    lastSyncDisplay: String,
    isDark: Boolean,
    onOpenSyncDialog: () -> Unit,
    onOpenMap: (String) -> Unit
) {
    var mainGroup by remember { mutableStateOf("all") } // "all", "food", "activity", "venue"
    var selectedCategory by remember { mutableStateOf("all") }
    var selectedVenue by remember { mutableStateOf("all") }
    var trendingOnly by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val subCategories = remember(mainGroup) {
        when (mainGroup) {
            "food" -> listOf("all" to "อาหารทั้งหมด") + DiscoverTaxonomy.FOOD_CATEGORIES
            "activity" -> listOf("all" to "กิจกรรมทั้งหมด") + DiscoverTaxonomy.ACTIVITY_CATEGORIES
            "venue" -> emptyList()
            else -> listOf("all" to "ทุกหมวดย่อย") + DiscoverTaxonomy.ALL_CATEGORIES
        }
    }

    val filtered = remember(places, mainGroup, selectedCategory, selectedVenue, trendingOnly, searchQuery) {
        val q = searchQuery.trim().lowercase()
        places.filter { place ->
            val groupMatch = when (mainGroup) {
                "food" -> DiscoverTaxonomy.isFoodCategory(place.category)
                "activity" -> DiscoverTaxonomy.isActivityCategory(place.category)
                else -> true
            }
            val categoryMatch = selectedCategory == "all" || place.category == selectedCategory
            val resolvedVenue = DiscoverTaxonomy.resolveVenueKey(place)
            val venueMatch = selectedVenue == "all" || resolvedVenue == selectedVenue
            val trendMatch = !trendingOnly || place.trending
            val queryMatch = q.isEmpty() ||
                place.name.lowercase().contains(q) ||
                place.area.lowercase().contains(q) ||
                place.highlight.lowercase().contains(q) ||
                DiscoverTaxonomy.categoryLabel(place.category).lowercase().contains(q) ||
                DiscoverTaxonomy.venueLabel(resolvedVenue).lowercase().contains(q)

            groupMatch && categoryMatch && venueMatch && trendMatch && queryMatch
        }
    }

    val hasActiveFilter = mainGroup != "all" ||
        selectedCategory != "all" ||
        selectedVenue != "all" ||
        trendingOnly ||
        searchQuery.isNotBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Card: Remote JSON Sync + Search + Filter Summary
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "สำรวจร้านฮิต กิจกรรม & อีเวนต์ติดเทรนด์",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "สัปดาห์: ${updatedWeek.ifBlank { "ปัจจุบัน" }} • ซิงก์: $lastSyncDisplay",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = onOpenSyncDialog) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ซิงก์ JSON")
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("ค้นหา บุฟเฟต์, รูฟท็อป, ล่องเรือ, CTW, BITEC, สิริกิติ์...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "ล้างคำค้นหา")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Row 1: Main Group Tabs + Trending Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val groups = listOf(
                            "all" to "ทั้งหมด (${places.size})",
                            "food" to "อาหาร & รูฟท็อป",
                            "activity" to "กิจกรรม & ล่องเรือ",
                            "venue" to "ตามสถานที่จัดงาน"
                        )
                        groups.forEach { (key, label) ->
                            FilterChip(
                                selected = mainGroup == key,
                                onClick = {
                                    mainGroup = key
                                    selectedCategory = "all"
                                },
                                label = { Text(label) }
                            )
                        }
                        FilterChip(
                            selected = trendingOnly,
                            onClick = { trendingOnly = !trendingOnly },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("ติดเทรนด์ตอนนี้") }
                        )
                    }

                    // Row 2: Food / Activity Subcategories
                    if (subCategories.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = when (mainGroup) {
                                    "food" -> "หมวดอาหาร (บุฟเฟต์ • โรงแรม • รูฟท็อป • คาเฟ่ • ดินเนอร์)"
                                    "activity" -> "หมวดกิจกรรม & ประสบการณ์ (อีเวนต์ • เวิร์กช็อป • จิตอาสา • ล่องเรือ)"
                                    else -> "กรองตามหมวดย่อย"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                subCategories.forEach { (catKey, catLabel) ->
                                    FilterChip(
                                        selected = selectedCategory == catKey,
                                        onClick = { selectedCategory = catKey },
                                        label = { Text(catLabel) }
                                    )
                                }
                            }
                        }
                    }

                    // Row 3: Major Event Venues
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "กรองตามสถานที่จัดงาน (True Digital/Cloud 11 • BITEC • ศูนย์ฯ สิริกิติ์ • CTW • Paragon • ซีคอน • สวนลุม • อิมแพ็ค)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedVenue == "all",
                                onClick = { selectedVenue = "all" },
                                label = { Text("ทุกสถานที่") }
                            )
                            DiscoverTaxonomy.VENUES.forEach { (vKey, vLabel) ->
                                FilterChip(
                                    selected = selectedVenue == vKey,
                                    onClick = {
                                        selectedVenue = if (selectedVenue == vKey) "all" else vKey
                                    },
                                    label = { Text(vLabel) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ผลลัพธ์: ${filtered.size} รายการ",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (hasActiveFilter) {
                            TextButton(
                                onClick = {
                                    mainGroup = "all"
                                    selectedCategory = "all"
                                    selectedVenue = "all"
                                    trendingOnly = false
                                    searchQuery = ""
                                }
                            ) {
                                Text("ล้างตัวกรองทั้งหมด")
                            }
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "ไม่พบรายการที่ตรงกับตัวกรองนี้",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "ลองเปลี่ยนหมวดหมู่หรือสถานที่จัดงาน หรือกดซิงก์ JSON เพื่อดึงอีเวนต์ล่าสุด",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    mainGroup = "all"
                                    selectedCategory = "all"
                                    selectedVenue = "all"
                                    trendingOnly = false
                                    searchQuery = ""
                                }
                            ) {
                                Text("แสดงทั้งหมด")
                            }
                            OutlinedButton(onClick = onOpenSyncDialog) {
                                Text("ซิงก์ JSON URL")
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { "${it.category}_${it.name}" }) { place ->
                DiscoverPlaceCard(
                    place = place,
                    isDark = isDark,
                    onSelectVenue = { venueKey -> selectedVenue = venueKey },
                    onSelectCategory = { catKey -> selectedCategory = catKey },
                    onOpenMap = { onOpenMap(place.mapQuery) }
                )
            }
        }
    }
}

@Composable
private fun DiscoverPlaceCard(
    place: DiscoverPlace,
    isDark: Boolean,
    onSelectVenue: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onOpenMap: () -> Unit
) {
    val catColor = discoverCategoryColor(place.category, isDark)
    val catLabel = DiscoverTaxonomy.categoryLabel(place.category)
    val resolvedVenue = DiscoverTaxonomy.resolveVenueKey(place)
    val venueLabel = DiscoverTaxonomy.venueLabel(resolvedVenue)
    val trendBadge = when {
        place.trendTag.isNotBlank() -> place.trendTag
        place.trending -> "ติดเทรนด์"
        else -> ""
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = catColor.copy(alpha = if (isDark) 0.2f else 0.12f),
                    border = BorderStroke(1.dp, catColor.copy(alpha = 0.5f)),
                    onClick = { onSelectCategory(place.category) }
                ) {
                    Text(
                        text = catLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = catColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (resolvedVenue != "other_venue" && venueLabel.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        onClick = { onSelectVenue(resolvedVenue) }
                    ) {
                        Text(
                            text = venueLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (trendBadge.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "★ $trendBadge",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = place.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "พิกัด: ${place.area} | เวลา: ${place.hours}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = place.highlight,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(onClick = onOpenMap) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("เปิด Google Maps")
                }
            }
        }
    }
}
