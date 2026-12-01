package com.fitcounter.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fitcounter.logic.fmt
import com.fitcounter.ui.screens.ChefScreen
import com.fitcounter.ui.screens.GoalsScreen
import com.fitcounter.ui.screens.HistoryScreen
import com.fitcounter.ui.screens.HomeScreen
import com.fitcounter.ui.screens.LogFoodScreen
import com.fitcounter.ui.screens.MealEditScreen
import com.fitcounter.ui.screens.MealRunScreen
import com.fitcounter.ui.screens.MealsScreen
import com.fitcounter.ui.screens.ProductDetailScreen
import com.fitcounter.ui.screens.ProductEditScreen
import com.fitcounter.ui.screens.ProductsScreen
import com.fitcounter.ui.screens.StatsScreen
import com.fitcounter.ui.screens.SuggestScreen
import com.fitcounter.ui.theme.Fc

object Routes {
    const val HOME = "home"
    const val PRODUCTS = "products"
    const val MEALS = "meals"
    const val STATS = "stats"
    const val GOALS = "goals"
    const val SUGGEST = "suggest"
    const val HISTORY = "history"
    const val CHEF = "chef"
    fun log(productId: Long = 0) = "log?productId=$productId"
    fun product(id: Long) = "product/$id"
    fun editProduct(id: Long = 0, barcode: String = "") = "editProduct?id=$id&barcode=$barcode"
    fun editMeal(id: Long = 0) = "editMeal/$id"
    fun runMeal(id: Long) = "runMeal/$id"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Dziś", Icons.Outlined.Home),
    Tab(Routes.PRODUCTS, "Produkty", Icons.Outlined.Inventory2),
    Tab(Routes.MEALS, "Posiłki", Icons.Outlined.RestaurantMenu),
    Tab(Routes.STATS, "Statystyki", Icons.Outlined.BarChart),
    Tab(Routes.GOALS, "Cele", Icons.Outlined.Flag),
)

@Composable
fun FitApp(vm: AppViewModel, startRoute: String? = null) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val overflow by vm.overflow.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    Scaffold(
        containerColor = Fc.Bg,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tabs.any { it.route == current }) {
                NavigationBar(containerColor = Fc.Surface, tonalElevation = 0.dp) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = current == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, tab.label) },
                            label = { Text(tab.label, maxLines = 1, softWrap = false, style = androidx.compose.material3.MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Fc.Bg,
                                indicatorColor = Fc.Accent,
                                selectedTextColor = Fc.Accent,
                            ),
                        )
                    }
                }
            }
        },
    ) { inner ->
        AppNavHost(nav, vm, Modifier.padding(inner), startRoute)
    }

    val update by vm.update.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    update?.let { u ->
        AlertDialog(
            onDismissRequest = { vm.dismissUpdate() },
            title = { Text("Nowa wersja Fit Counter") },
            text = {
                Text(
                    "Dostępny jest build ${u.versionCode}" + (if (u.channel == "preview") " (wersja testowa)" else "") +
                        ", a masz ${com.fitcounter.BuildConfig.VERSION_CODE}. Pobierz APK i otwórz go – zainstaluje się jako aktualizacja, dane zostaną."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.dismissUpdate()
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u.apkUrl))) }
                }) { Text("Pobierz") }
            },
            dismissButton = { TextButton(onClick = { vm.dismissUpdate() }) { Text("Później") } },
        )
    }

    overflow?.let { q ->
        AlertDialog(
            onDismissRequest = { vm.answerOverflow(OverflowAnswer.CORRECT) },
            title = { Text("Przekroczono zawartość paczki") },
            text = {
                Text(
                    "W paczce „${q.product.name}” zostało ok. ${q.usage.remaining.fmt()} g, a wpisujesz ${q.grams.fmt()} g.\n\n" +
                        "Czy paczka została zużyta? Możesz ją zamknąć, przejść do nowej paczki (nadwyżka trafi do nowej) " +
                        "albo wrócić i poprawić ilość."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.answerOverflow(OverflowAnswer.CLOSE_PACKAGE) }) { Text("Tak, zamknij paczkę") }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Column {
                    TextButton(onClick = { vm.answerOverflow(OverflowAnswer.NEXT_PACKAGE) }) { Text("Zamknij i otwórz nową") }
                    TextButton(onClick = { vm.answerOverflow(OverflowAnswer.CORRECT) }) { Text("Popraw ilość") }
                }
            },
        )
    }
}


@Composable
private fun AppNavHost(nav: NavHostController, vm: AppViewModel, modifier: Modifier, startRoute: String?) {
    NavHost(nav, startDestination = Routes.HOME, modifier = modifier) {
        composable(Routes.HOME) { HomeScreen(vm, nav) }
        composable(Routes.PRODUCTS) { ProductsScreen(vm, nav) }
        composable(Routes.MEALS) { MealsScreen(vm, nav) }
        composable(Routes.STATS) { StatsScreen(vm, nav) }
        composable(Routes.GOALS) { GoalsScreen(vm) }
        composable(Routes.SUGGEST) { SuggestScreen(vm, nav) }
        composable(Routes.HISTORY) { HistoryScreen(vm, nav) }
        composable(Routes.CHEF) { ChefScreen(vm, nav) }
        composable(
            "log?productId={productId}",
            arguments = listOf(navArgument("productId") { type = NavType.LongType; defaultValue = 0L }),
        ) { LogFoodScreen(vm, nav, it.arguments?.getLong("productId") ?: 0L) }
        composable("product/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            ProductDetailScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
        }
        composable(
            "editProduct?id={id}&barcode={barcode}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                navArgument("barcode") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { ProductEditScreen(vm, nav, it.arguments?.getLong("id") ?: 0L, it.arguments?.getString("barcode").orEmpty()) }
        composable("editMeal/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            MealEditScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
        }
        composable("runMeal/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            MealRunScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
        }
    }
    LaunchedEffect(Unit) {
        if (startRoute != null && startRoute != Routes.HOME) runCatching { nav.navigate(startRoute) }
    }
}
