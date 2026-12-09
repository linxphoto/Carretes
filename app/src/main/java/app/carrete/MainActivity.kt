package app.carrete

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.carrete.ui.CarreteTheme
import app.carrete.ui.HomeScreen
import app.carrete.ui.MarkScreen
import app.carrete.ui.MeterScreen
import app.carrete.ui.RollDetailScreen
import app.carrete.ui.RollsScreen
import app.carrete.ui.ScanTagScreen
import app.carrete.ui.SettingsScreen
import app.carrete.ui.SlateScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val debuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) intent?.getStringExtra("look")?.let { app.carrete.data.Prefs(this).look = it }
        I18n.choice = app.carrete.data.Prefs(this).lang
        app.carrete.ui.Pal.look = runCatching { app.carrete.ui.Look.valueOf(app.carrete.data.Prefs(this).look) }
            .getOrDefault(app.carrete.ui.Look.RAMS)
        app.carrete.ui.Pal.ramsMode = runCatching { app.carrete.ui.RamsMode.valueOf(app.carrete.data.Prefs(this).ramsMode) }
            .getOrDefault(app.carrete.ui.RamsMode.AUTO)
        app.carrete.ui.Pal.systemDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        setContent { CarreteTheme { CarreteApp() } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }
}

@Composable
fun CarreteApp(vm: AppViewModel = viewModel()) {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val locPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refreshLocation()
    }
    // Solo en compilaciones de depuración: `adb shell am start -n app.carrete/.MainActivity --es route roll/1`
    // abre directamente una pantalla (útil para revisar la interfaz desde el ordenador).
    val debugRoute = remember {
        val debuggable = (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) (ctx as? android.app.Activity)?.intent?.getStringExtra("route") else null
    }
    LaunchedEffect(debugRoute) { debugRoute?.let { runCatching { nav.navigate(it) } } }
    LaunchedEffect(Unit) {
        if (ctx.hasLocationPermission()) vm.refreshLocation()
        else if (vm.prefs.useGps) locPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    // Iconos de la barra de estado oscuros sobre el fondo claro del estilo Rams.
    val look = app.carrete.ui.Pal.look
    val lightBars = look == app.carrete.ui.Look.RAMS && !app.carrete.ui.Pal.night
    LaunchedEffect(lightBars) {
        val activity = ctx as? ComponentActivity ?: return@LaunchedEffect
        val t = android.graphics.Color.TRANSPARENT
        activity.enableEdgeToEdge(
            statusBarStyle = if (lightBars) androidx.activity.SystemBarStyle.light(t, t) else androidx.activity.SystemBarStyle.dark(t),
            navigationBarStyle = if (lightBars) androidx.activity.SystemBarStyle.light(t, t) else androidx.activity.SystemBarStyle.dark(t),
        )
    }

    NavHost(
        navController = nav,
        startDestination = "home",
        enterTransition = { fadeIn(tween(160)) },
        exitTransition = { fadeOut(tween(160)) },
    ) {
        composable("home") { HomeScreen(vm, nav) }
        composable("slate") { SlateScreen(vm, nav) }
        composable("rolls") { RollsScreen(vm, nav) }
        composable("meter") { MeterScreen(vm, nav) }
        composable("settings") { SettingsScreen(vm, nav) }
        composable("roll/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            RollDetailScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
        }
        composable("scans/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            ScanTagScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
        }
        composable(
            "mark/{rollId}?markId={markId}",
            arguments = listOf(
                navArgument("rollId") { type = NavType.LongType },
                navArgument("markId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) {
            MarkScreen(vm, nav, it.arguments?.getLong("rollId") ?: 0L, it.arguments?.getLong("markId") ?: -1L)
        }
    }
}
