package com.deadrater.vitaflow.lab

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import android.os.Build
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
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
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while(true){AccountAuth.check(applicationContext);delay(60000)}
            }
        }
        setContent {
            LabTheme {
                val auth by AccountAuth.state.collectAsState()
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
    primary=Color(0xFF116B49), onPrimary=Color.White,
    primaryContainer=Color(0xFFD8F5E5), onPrimaryContainer=Color(0xFF12472F),
    secondary=Color(0xFF476B5B), secondaryContainer=Color(0xFFE0F0E7), onSecondaryContainer=Color(0xFF17432F),
    background=Color(0xFFF3F7F4), onBackground=Color(0xFF17261F),
    surface=Color(0xFFF3F7F4), onSurface=Color(0xFF17261F),
    surfaceContainer=Color.White, surfaceContainerHigh=Color(0xFFE8F0EB),
    surfaceVariant=Color(0xFFE5EEE8), onSurfaceVariant=Color(0xFF52645A), outlineVariant=Color(0xFFD4E0D9)
)
private val darkColors = darkColorScheme(
    primary=Color(0xFF83E6B3), onPrimary=Color(0xFF103823),
    primaryContainer=Color(0xFF214C36), onPrimaryContainer=Color(0xFFD0F9DF),
    secondary=Color(0xFFAACDBA), secondaryContainer=Color(0xFF244634), onSecondaryContainer=Color(0xFFB4F1CF),
    background=Color(0xFF081410), onBackground=Color(0xFFEEF6F0),
    surface=Color(0xFF081410), onSurface=Color(0xFFEEF6F0),
    surfaceContainer=Color(0xFF16231F), surfaceContainerHigh=Color(0xFF202F2A),
    surfaceVariant=Color(0xFF21342A), onSurfaceVariant=Color(0xFFB1C6B9), outlineVariant=Color(0xFF30463A)
)

@Composable
private fun LabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColors else lightColors,
        shapes = Shapes(small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(20.dp),large=RoundedCornerShape(28.dp)),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabApp(account: AccessAccount) {
    var route by rememberSaveable { mutableStateOf(LabScreen.HOME.name) }
    val screen=LabScreen.fromRoute(route)
    val tabs=listOf(LabScreen.HOME,LabScreen.FOOD,LabScreen.HEALTH,LabScreen.SETTINGS)
    val holder=rememberSaveableStateHolder()
    BackHandler(enabled=screen!=LabScreen.HOME){route=if(screen in tabs)LabScreen.HOME.name else LabScreen.SETTINGS.name}
    Scaffold(
        containerColor=MaterialTheme.colorScheme.background,
        topBar={
            Column {
                TopAppBar(title={
                    Text(when(screen){
                        LabScreen.HOME->stringResource(R.string.nav_today)
                        LabScreen.FOOD->stringResource(R.string.flow_add_title)
                        LabScreen.HEALTH->stringResource(R.string.nav_health)
                        else->stringResource(screen.titleRes())
                    },style=MaterialTheme.typography.headlineSmall)
                },navigationIcon={
                    if(screen !in tabs)TextButton(onClick={route=LabScreen.SETTINGS.name}){Text(stringResource(R.string.back))}
                },colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))
                val authState by AccountAuth.state.collectAsState()
                if(authState.offline) Text(stringResource(R.string.auth_offline),modifier=Modifier.padding(horizontal=20.dp,vertical=4.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelSmall)
                GlobalDownloadBar()
            }
        },
        bottomBar={
            NavigationBar(containerColor=MaterialTheme.colorScheme.surfaceContainer,tonalElevation=0.dp){
                tabs.forEach{tab->
                    val selected=screen==tab||(tab==LabScreen.SETTINGS&&screen !in tabs)
                    NavigationBarItem(selected=selected,onClick={route=tab.name},
                        icon={FlowIcon(when(tab){LabScreen.HOME->"home";LabScreen.FOOD->"food";LabScreen.HEALTH->"health";else->"settings"},tint=if(selected)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)},
                        label={Text(stringResource(when(tab){LabScreen.HOME->R.string.nav_today;LabScreen.FOOD->R.string.nav_food;LabScreen.HEALTH->R.string.nav_health;else->R.string.nav_settings}))},
                        colors=NavigationBarItemDefaults.colors(indicatorColor=MaterialTheme.colorScheme.primaryContainer,selectedTextColor=MaterialTheme.colorScheme.primary,unselectedTextColor=MaterialTheme.colorScheme.onSurfaceVariant))
                }
            }
        }
    ){padding->
        AnimatedContent(targetState=screen,modifier=Modifier.fillMaxSize().padding(padding),
            transitionSpec={
                (fadeIn(tween(220))+slideInHorizontally(tween(300)){it/14}) togetherWith
                (fadeOut(tween(120))+slideOutHorizontally(tween(220)){-it/20})
            },label="screen"){target->
            holder.SaveableStateProvider(target.name){
                LazyColumn(Modifier.fillMaxSize(),contentPadding=androidx.compose.foundation.layout.PaddingValues(16.dp,4.dp,16.dp,24.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    when(target){
                        LabScreen.HOME,LabScreen.DIARY->item{DiaryPanel(onAdd={route=LabScreen.FOOD.name})}
                        LabScreen.FOOD->item{FoodStudio(onDone={route=LabScreen.HOME.name})}
                        LabScreen.HEALTH->item{HealthOverview()}
                        LabScreen.SETTINGS->{
                            item{AccountSettings(account)}
                            item{Text(stringResource(R.string.flow_preferences),style=MaterialTheme.typography.titleMedium)}
                            item{FlowSetting(stringResource(R.string.ai_title),stringResource(R.string.flow_ai_subtitle)){route=LabScreen.AI.name}}
                            item{FlowSetting(stringResource(R.string.nutrition_title),stringResource(R.string.flow_nutrition_subtitle)){route=LabScreen.NUTRITION.name}}
                            item{
                                var updates by rememberSaveable{mutableStateOf(false)}
                                FlowSetting(stringResource(R.string.auth_updates),BuildConfig.VERSION_NAME){updates=!updates}
                                AnimatedVisibility(updates){UpdatePanel()}
                            }
                            item{
                                var expanded by rememberSaveable{mutableStateOf(false)}
                                TextButton(onClick={expanded=!expanded}){Text(stringResource(R.string.flow_developer))}
                                AnimatedVisibility(expanded){
                                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                                        FlowSetting(stringResource(R.string.debug_title),BuildConfig.VERSION_NAME){route=LabScreen.DEBUG.name}
                                        FlowSetting(stringResource(R.string.health_title),stringResource(R.string.health_description)){route=LabScreen.CLOUD.name}
                                        Text(Build.MANUFACTURER+" "+Build.MODEL,style=MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        LabScreen.AI->item{LocalAiPanel(showFood=false)}
                        LabScreen.NUTRITION->item{NutritionEditor()}
                        LabScreen.DEBUG->item{DebugPanel()}
                        LabScreen.CLOUD->item{HealthInspector()}
                        else->item{Text(stringResource(R.string.not_implemented))}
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
    LabScreen.CLOUD -> R.string.health_title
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
