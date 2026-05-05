package com.ritesh.cashiro.presentation.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.ritesh.cashiro.presentation.ui.icons.FavoriteChart
import com.ritesh.cashiro.presentation.ui.icons.Home
import com.ritesh.cashiro.presentation.ui.icons.Iconax
import com.ritesh.cashiro.presentation.ui.icons.WalletMoney
import kotlin.reflect.KClass
import com.ritesh.cashiro.presentation.navigation.Analytics as AnalyticsDestination
import com.ritesh.cashiro.presentation.navigation.Home as HomeDestination
import com.ritesh.cashiro.presentation.navigation.Plans as PlansDestination

sealed class BottomNavItem(
    val route: String,
    val title: String,
    val icon: ImageVector,
    val destination: Any,
    val destinationType: KClass<*>
) {
    data object Home : BottomNavItem(
        route = "home",
        title = "Home",
        icon = Iconax.Home,
        destination = HomeDestination,
        destinationType = HomeDestination::class
    )

    data object Analytics : BottomNavItem(
        route = "analytics",
        title = "Analytics",
        icon = Iconax.FavoriteChart,
        destination = AnalyticsDestination,
        destinationType = AnalyticsDestination::class
    )

    data object Plans : BottomNavItem(
        route = "plans",
        title = "Planes",
        icon = Iconax.WalletMoney,
        destination = PlansDestination,
        destinationType = PlansDestination::class
    )
}
