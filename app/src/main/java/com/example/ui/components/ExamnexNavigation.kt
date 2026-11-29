package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExamnexTheme

object NavRoutes {
    const val LANDING = "landing"
    const val AUTH_LOGIN = "auth_login"
    const val AUTH_REGISTER = "auth_register"
    const val AUTH_FORGOT = "auth_forgot"

    // Main Bottom Nav Tabs
    const val HOME = "dashboard"
    const val TEACHER = "ai_teacher"
    const val DAILY = "daily_training"
    const val PYQ = "pyq_intelligence"

    // Secondary Modules inside More Bottom Sheet
    const val EXAMS = "exam_selection"
    const val WEEKLY_TESTS = "weekly_tests"
    const val MONTHLY_MOCKS = "monthly_mocks"
    const val MISTAKE_BOOK = "mistake_book"
    const val SMART_REVISION = "smart_revision"
    const val ANALYTICS = "analytics"
    const val ACHIEVEMENTS = "achievements"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
}

data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

val mainBottomTabs = listOf(
    BottomNavTab(NavRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, "tab_home"),
    BottomNavTab(NavRoutes.TEACHER, "Teacher", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "tab_teacher"),
    BottomNavTab(NavRoutes.DAILY, "Daily", Icons.Filled.Bolt, Icons.Outlined.Bolt, "tab_daily"),
    BottomNavTab(NavRoutes.PYQ, "PYQs", Icons.Filled.LibraryBooks, Icons.Outlined.LibraryBooks, "tab_pyq"),
)

data class MoreModuleItem(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val testTag: String,
)

val moreModules = listOf(
    MoreModuleItem(NavRoutes.EXAMS, "My Exams", "9 exam tracks", Icons.Outlined.School, "more_exams"),
    MoreModuleItem(NavRoutes.WEEKLY_TESTS, "Weekly Tests", "Scheduled sprints", Icons.Outlined.EventNote, "more_weekly"),
    MoreModuleItem(NavRoutes.MONTHLY_MOCKS, "Monthly Mocks", "Full simulations", Icons.Outlined.Assignment, "more_monthly"),
    MoreModuleItem(NavRoutes.MISTAKE_BOOK, "Mistake Book", "Retry weak spots", Icons.Outlined.BookmarkRemove, "more_mistakes"),
    MoreModuleItem(NavRoutes.SMART_REVISION, "Smart Revision", "Flashcard recall", Icons.Outlined.Psychology, "more_revision"),
    MoreModuleItem(NavRoutes.ANALYTICS, "Analytics", "Score & accuracy", Icons.Outlined.Insights, "more_analytics"),
    MoreModuleItem(NavRoutes.ACHIEVEMENTS, "Achievements", "XP & badges", Icons.Outlined.EmojiEvents, "more_achievements"),
    MoreModuleItem(NavRoutes.PROFILE, "Profile", "Goals & target", Icons.Outlined.Person, "more_profile"),
    MoreModuleItem(NavRoutes.SETTINGS, "Settings", "Language & theme", Icons.Outlined.Settings, "more_settings"),
    MoreModuleItem(NavRoutes.LANDING, "Landing Page", "Overview & FAQs", Icons.Outlined.Web, "more_landing"),
)

@Composable
fun ExamnexBottomNavigationBar(
    currentRoute: String?,
    isWideScreen: Boolean,
    onNavigateTab: (String) -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val isMoreRoute = moreModules.any { it.route == currentRoute && it.route != NavRoutes.LANDING }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
                horizontal = if (isWideScreen) 24.dp else 12.dp,
                vertical = if (isWideScreen) 12.dp else 8.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .then(if (isWideScreen) Modifier.widthIn(max = 600.dp) else Modifier.fillMaxWidth())
                .heightIn(min = 68.dp),
            shape = RoundedCornerShape(22.dp),
            color = colors.surfaceCard,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                mainBottomTabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    BottomDockItem(
                        label = tab.label,
                        icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        selected = selected,
                        onClick = { onNavigateTab(tab.route) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag(tab.testTag),
                    )
                }
                BottomDockItem(
                    label = "More",
                    icon = if (isMoreRoute) Icons.Filled.GridView else Icons.Outlined.GridView,
                    selected = isMoreRoute,
                    onClick = onOpenMore,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_more"),
                )
            }
        }
    }
}

@Composable
private fun BottomDockItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val reducedMotion = rememberPrefersReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val activeContentColor = Color(0xFFF7F7F0)
    val duration = if (reducedMotion) 0 else 200

    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.activeNav else colors.surfaceCard.copy(alpha = 0f),
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
        label = "navPillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) activeContentColor else colors.secondaryText,
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
        label = "navItemFg",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected && !reducedMotion) 1.08f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.75f),
        label = "navIconScale",
    )

    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .examnexPressScale(interactionSource)
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            )
            .padding(vertical = 7.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamnexMoreBottomSheet(
    currentRoute: String?,
    onDismiss: () -> Unit,
    onSelectRoute: (String) -> Unit,
) {
    val colors = ExamnexTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.creamBackground,
        contentColor = colors.primaryText,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Study Modules",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryText,
                    )
                    Text(
                        text = "Quick jump across all EXAMNEX AI workspaces",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.heightIn(max = 480.dp),
            ) {
                items(moreModules, key = { it.route }) { item ->
                    val isActive = currentRoute == item.route
                    val tileInteraction = remember { MutableInteractionSource() }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 74.dp)
                            .examnexPressScale(tileInteraction)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(
                                interactionSource = tileInteraction,
                                indication = androidx.compose.foundation.LocalIndication.current,
                            ) {
                                onDismiss()
                                onSelectRoute(item.route)
                            }
                            .testTag(item.testTag),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isActive) colors.softSage else colors.surfaceCard,
                        border = BorderStroke(1.dp, if (isActive) colors.activeNav else colors.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (isActive) colors.activeNav else colors.softSageMuted),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.title,
                                    tint = if (isActive) Color(0xFFF7F7F0) else colors.deepOlive,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
