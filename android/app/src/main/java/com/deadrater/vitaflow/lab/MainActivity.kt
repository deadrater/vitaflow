package com.deadrater.vitaflow.lab

import android.content.Intent
import android.os.Build
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LabTheme {
                val auth by AccountAuth.state.collectAsState()
                LaunchedEffect(Unit) {
                    AccountAuth.check(applicationContext)
                    while(true){delay(60000);AccountAuth.check(applicationContext)}
                }
                val account=auth.account
                if(account?.status=="approved") key(account.userId) { LabApp(account) }
                else AuthGate(auth)
            }
        }
        handleAuth(intent)
    }
    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuth(intent)
    }
    private fun handleAuth(intent:Intent?) {
        val uri=intent?.data ?: return
        lifecycleScope.launch { AccountAuth.callback(applicationContext,uri) }
    }
}

private val lightColors = lightColorScheme(
    primary = Color(0xFF08784E),
    secondary = Color(0xFF4A6356),
    background = Color(0xFFF5FAF6),
    surface = Color(0xFFF5FAF6)
)
private val darkColors = darkColorScheme(
    primary = Color(0xFF64E2A3),
    secondary = Color(0xFFACCDBB),
    background = Color(0xFF101412),
    surface = Color(0xFF101412),
    surfaceVariant = Color(0xFF26352C)
)

@Composable
private fun LabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColors else lightColors,
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabApp(account: AccessAccount) {
    var route by rememberSaveable { mutableStateOf(LabScreen.HOME.name) }
    val screen = LabScreen.fromRoute(route)
    val tabs = listOf(LabScreen.HOME, LabScreen.FOOD, LabScreen.HEALTH, LabScreen.SETTINGS)
    BackHandler(enabled = screen != LabScreen.HOME) { route = if (screen in tabs) LabScreen.HOME.name else LabScreen.SETTINGS.name }

    Scaffold(
        topBar = {
            Column {
            TopAppBar(
                title = { Text(if (screen == LabScreen.HOME) "VITAFLOW" else stringResource(screen.titleRes())) },
                navigationIcon = {
                    if (screen !in tabs && screen != LabScreen.DIARY) {
                        TextButton(onClick = { route = LabScreen.SETTINGS.name }) {
                            Text(stringResource(R.string.back))
                        }
                    }
                }
            )
            GlobalDownloadBar()
            }
        },
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    val selected = screen == tab || (tab == LabScreen.HOME && screen == LabScreen.DIARY) || (tab == LabScreen.SETTINGS && screen !in tabs && screen != LabScreen.DIARY)
                    NavigationBarItem(selected = selected, onClick = { route = tab.name },
                        icon = { Text(when(tab) { LabScreen.HOME -> "◉"; LabScreen.FOOD -> "＋"; LabScreen.HEALTH -> "♥"; else -> "⚙" }, style = MaterialTheme.typography.titleLarge) },
                        label = { Text(stringResource(when(tab) { LabScreen.HOME -> R.string.nav_today; LabScreen.FOOD -> R.string.nav_food; LabScreen.HEALTH -> R.string.nav_health; else -> R.string.nav_settings })) })
                }
            }
        }
    ) { padding ->
        if (screen == LabScreen.SETTINGS) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        stringResource(R.string.engineering_build, BuildConfig.VERSION_NAME),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(stringResource(R.string.home_intro), modifier = Modifier.padding(top = 8.dp))
                }
                item { AccountSettings(account) }
                item { UpdatePanel() }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(stringResource(R.string.test_device), style = MaterialTheme.typography.labelMedium)
                            Text("${Build.MANUFACTURER} ${Build.MODEL}", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                items(LabScreen.modules.filter { it !in tabs && it != LabScreen.DIARY }, key = { it.name }) { module ->
                    Card(onClick = { route = module.name }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(module.titleRes()), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(module.descriptionRes()), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(if (module in listOf(LabScreen.DEBUG, LabScreen.HEALTH, LabScreen.FOOD, LabScreen.AI, LabScreen.NUTRITION, LabScreen.DIARY)) R.string.status_available else R.string.status_planned),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (screen != LabScreen.HOME && screen != LabScreen.DIARY && screen != LabScreen.FOOD) item { Text(stringResource(screen.descriptionRes()), style = MaterialTheme.typography.bodyLarge) }
                if (screen == LabScreen.DEBUG) {
                    item { DebugPanel() }
                } else if (screen == LabScreen.HEALTH) {
                    item { HealthInspector() }
                } else if (screen == LabScreen.FOOD || screen == LabScreen.AI) {
                    item { LocalAiPanel(showFood = screen == LabScreen.FOOD) }
                } else if (screen == LabScreen.DIARY || screen == LabScreen.HOME) {
                    item { DiaryPanel(onAdd = { route = LabScreen.FOOD.name }) }
                } else if (screen == LabScreen.NUTRITION) {
                    item { NutritionEditor() }
                } else {
                    item {
                        Card {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(stringResource(R.string.status_planned), color = MaterialTheme.colorScheme.primary)
                                Text(stringResource(R.string.not_implemented), modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DebugPanel() {
    var uptime by rememberSaveable { mutableStateOf(SystemClock.elapsedRealtime() / 1000) }
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DebugRow(stringResource(R.string.debug_version), BuildConfig.VERSION_NAME)
            DebugRow(stringResource(R.string.debug_package), BuildConfig.APPLICATION_ID)
            DebugRow(stringResource(R.string.debug_build_type), BuildConfig.BUILD_TYPE)
            DebugRow(stringResource(R.string.debug_device), "${Build.MANUFACTURER} ${Build.MODEL}")
            DebugRow(stringResource(R.string.debug_android), "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            DebugRow(stringResource(R.string.debug_abi), Build.SUPPORTED_ABIS.joinToString())
            DebugRow(stringResource(R.string.debug_uptime), stringResource(R.string.seconds_value, uptime))
            TextButton(onClick = { uptime = SystemClock.elapsedRealtime() / 1000 }) {
                Text(stringResource(R.string.refresh))
            }
            Text(stringResource(R.string.debug_privacy), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DebugRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider()
}

@StringRes
private fun LabScreen.titleRes(): Int = when (this) {
    LabScreen.HOME -> R.string.app_name
    LabScreen.SETTINGS -> R.string.nav_settings
    LabScreen.HEALTH -> R.string.health_title
    LabScreen.FOOD -> R.string.food_title
    LabScreen.AI -> R.string.ai_title
    LabScreen.DIARY -> R.string.diary_title
    LabScreen.NUTRITION -> R.string.nutrition_title
    LabScreen.BENCHMARK -> R.string.benchmark_title
    LabScreen.CLOUD -> R.string.cloud_title
    LabScreen.DEBUG -> R.string.debug_title
}

@StringRes
private fun LabScreen.descriptionRes(): Int = when (this) {
    LabScreen.HOME -> R.string.home_intro
    LabScreen.SETTINGS -> R.string.home_intro
    LabScreen.HEALTH -> R.string.health_description
    LabScreen.FOOD -> R.string.food_description
    LabScreen.AI -> R.string.ai_description
    LabScreen.DIARY -> R.string.diary_description
    LabScreen.NUTRITION -> R.string.nutrition_description
    LabScreen.BENCHMARK -> R.string.benchmark_description
    LabScreen.CLOUD -> R.string.cloud_description
    LabScreen.DEBUG -> R.string.debug_description
}
