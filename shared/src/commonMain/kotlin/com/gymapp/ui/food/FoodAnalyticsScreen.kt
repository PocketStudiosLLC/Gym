package com.gymapp.ui.food

import com.gymapp.platform.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymapp.LocalAppContainer
import kotlinx.datetime.LocalDate

private enum class FoodTab(val label: String) { WEIGHT("Weight"), FOOD("Food"), WATER("Water") }
private enum class FoodRange(val label: String) { DAY("1 Day"), WEEK("1 Week"), TOTAL("Total") }

/** Food analytics: Weight / Food / Water tabs (opens on Food), each with 1 Day / 1 Week / Total. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodAnalyticsScreen(onBack: () -> Unit) {
    val app = LocalAppContainer.current
    val weights by app.food.weights.collectAsState(initial = emptyList())
    val meals by app.food.meals.collectAsState(initial = emptyList())
    val water by app.food.water.collectAsState(initial = emptyList())
    val profile by app.settings.profile.collectAsState(initial = com.gymapp.data.Profile())
    var tab by rememberSaveable { mutableStateOf(FoodTab.FOOD) }
    var range by rememberSaveable { mutableStateOf(FoodRange.WEEK) }
    val today = com.gymapp.platform.today()
    val weekStart = today.minusDays(6)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Food Analytics") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab.ordinal, containerColor = MaterialTheme.colorScheme.background) {
                FoodTab.entries.forEach { t ->
                    Tab(
                        selected = tab == t,
                        onClick = { tab = t },
                        text = { Text(t.label) },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    FoodRange.entries.forEachIndexed { i, r ->
                        SegmentedButton(
                            selected = range == r,
                            onClick = { range = r },
                            shape = SegmentedButtonDefaults.itemShape(i, FoodRange.entries.size),
                        ) { Text(r.label) }
                    }
                }
                fun inRange(d: LocalDate) = when (range) {
                    FoodRange.DAY -> d == today
                    FoodRange.WEEK -> !d.isBefore(weekStart) && !d.isAfter(today)
                    FoodRange.TOTAL -> true
                }
                /** The days the charts cover; Total runs from the first entry to today. */
                fun days(first: LocalDate?) = when (range) {
                    FoodRange.DAY -> listOf(today)
                    FoodRange.WEEK -> dateRange(weekStart, today)
                    FoodRange.TOTAL -> dateRange(first ?: today, today)
                }
                when (tab) {
                    FoodTab.WEIGHT -> {
                        val w = weights.filter { inRange(it.date) }
                        if (w.isEmpty()) AnalyticsEmpty("weight") else WeightAnalytics(w, days(weights.minOfOrNull { it.date }))
                    }
                    FoodTab.FOOD -> {
                        val m = meals.filter { inRange(it.date) }
                        val d = water.filter { inRange(it.date) && it.calories > 0 }
                        if (m.isEmpty() && d.isEmpty()) AnalyticsEmpty("food")
                        else FoodAnalytics(m, d, days((meals.map { it.date } + d.map { it.date }).minOrNull()), profile, today)
                    }
                    FoodTab.WATER -> {
                        val w = water.filter { inRange(it.date) }
                        if (w.isEmpty()) AnalyticsEmpty("water") else WaterAnalytics(w, days(water.minOfOrNull { it.date }), today)
                    }
                }
            }
        }
    }
}

