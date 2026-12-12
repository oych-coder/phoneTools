package com.example.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.isWideLandscape
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onToolSelected: (ToolCatalogItem) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val animatedTabAccent by animateColorAsState(
        targetValue = uiState.selectedTab.accentColor,
        animationSpec = tween(durationMillis = 260),
        label = "homeTabAccent"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .precisionInstrumentBackdrop(glowColor = animatedTabAccent.copy(alpha = 0.16f))
    ) {
        if (isWideLandscape(maxWidth, maxHeight)) {
            Row(modifier = Modifier.fillMaxSize()) {
                MinimalFiveTabNavRail(
                    selectedTab = uiState.selectedTab,
                    onTabSelected = viewModel::selectTab
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    // Compact single-line header for landscape
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(animatedTabAccent)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${uiState.selectedTab.label} · ${uiState.selectedTab.subtitle}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextNeutralGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = animatedTabAccent.copy(alpha = 0.13f),
                            border = BorderStroke(0.7.dp, animatedTabAccent.copy(alpha = 0.34f)),
                            tonalElevation = 0.dp
                        ) {
                            Text(
                                text = uiState.selectedTab.codeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = animatedTabAccent,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = uiState.selectedTab,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(durationMillis = 190)) togetherWith
                                fadeOut(animationSpec = tween(durationMillis = 130))
                        },
                        label = "homeTabCardCrossfadeLandscape",
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) { targetTab ->
                        val tabTools = remember(targetTab, uiState.tools) {
                            uiState.tools.filter { it.tab == targetTab }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("home_category_card_column"),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            tabTools.forEach { tool ->
                                MinimalLandscapeToolCard(
                                    tool = tool,
                                    accentColor = targetTab.accentColor,
                                    onClick = { onToolSelected(tool) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    MinimalFiveTabBottomBar(
                        selectedTab = uiState.selectedTab,
                        onTabSelected = viewModel::selectTab
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(bottom = innerPadding.calculateBottomPadding()),
                    contentAlignment = Alignment.TopCenter
                ) {
                    // Single-screen zero-scroll 3-card precision instrument workbench
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        // Header with dynamic category identity indicator
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPureWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = animatedTabAccent.copy(alpha = 0.13f),
                                    border = BorderStroke(0.7.dp, animatedTabAccent.copy(alpha = 0.34f)),
                                    tonalElevation = 0.dp
                                ) {
                                    Text(
                                        text = uiState.selectedTab.codeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = animatedTabAccent,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(animatedTabAccent)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${uiState.selectedTab.label} · ${uiState.selectedTab.subtitle}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextNeutralGray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        AnimatedContent(
                            targetState = uiState.selectedTab,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(durationMillis = 190)) togetherWith
                                    fadeOut(animationSpec = tween(durationMillis = 130))
                            },
                            label = "homeTabCardCrossfade",
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) { targetTab ->
                            val tabTools = remember(targetTab, uiState.tools) {
                                uiState.tools.filter { it.tab == targetTab }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("home_category_card_column"),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                tabTools.forEach { tool ->
                                    MinimalToolCard(
                                        tool = tool,
                                        accentColor = targetTab.accentColor,
                                        onClick = { onToolSelected(tool) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalLandscapeToolCard(
    tool: ToolCatalogItem,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val dockShape = RoundedCornerShape(14.dp)

    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accentColor.copy(alpha = 0.24f)),
                onClick = onClick
            )
            .testTag("tool_card_${tool.route}"),
        shape = shape,
        color = SurfaceCard,
        border = BorderStroke(0.8.dp, SurfaceBorder),
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.028f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(dockShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        accentColor.copy(alpha = 0.18f),
                                        accentColor.copy(alpha = 0.08f)
                                    )
                                )
                            )
                            .border(0.8.dp, accentColor.copy(alpha = 0.34f), dockShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tool.icon,
                            contentDescription = tool.title,
                            tint = if (tool.isImplemented) accentColor else TextNeutralGray,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    if (tool.isImplemented) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(SurfaceControl)
                                .border(0.7.dp, SurfaceBorderHighlight.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextNeutralGray,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = tool.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (tool.isImplemented) TextPureWhite else TextNeutralGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceRecessed)
                            .border(0.6.dp, SurfaceBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = tool.specTag,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            color = accentColor.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = tool.shortDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tool.isImplemented) TextNeutralGray else TextMutedGray,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalFiveTabNavRail(
    selectedTab: HomeTab,
    onTabSelected: (HomeTab) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .testTag("five_tab_nav_rail"),
        color = OledBlack.copy(alpha = 0.96f),
        tonalElevation = 0.dp
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Start + WindowInsetsSides.Vertical
                        )
                    )
                    .width(82.dp)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HomeTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) tab.accentColor.copy(alpha = 0.17f) else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "railPillBg_${tab.name}"
                    )
                    val pillBorder by animateColorAsState(
                        targetValue = if (isSelected) tab.accentColor.copy(alpha = 0.34f) else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "railPillBorder_${tab.name}"
                    )
                    val itemColor by animateColorAsState(
                        targetValue = if (isSelected) tab.accentColor else TextNeutralGray,
                        animationSpec = tween(durationMillis = 180),
                        label = "railItemFg_${tab.name}"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = tab.accentColor.copy(alpha = 0.22f)),
                                onClick = {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onTabSelected(tab)
                                    }
                                }
                            )
                            .testTag("nav_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(46.dp)
                                    .height(26.dp)
                                    .clip(CircleShape)
                                    .background(pillColor)
                                    .border(0.7.dp, pillBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) tab.filledIcon else tab.icon,
                                    contentDescription = tab.label,
                                    tint = itemColor,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = itemColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            VerticalDivider(thickness = 0.8.dp, color = SurfaceBorder)
        }
    }
}

@Composable
private fun MinimalToolCard(
    tool: ToolCatalogItem,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val dockShape = RoundedCornerShape(15.dp)

    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accentColor.copy(alpha = 0.24f)),
                onClick = onClick
            )
            .testTag("tool_card_${tool.route}"),
        shape = shape,
        color = SurfaceCard,
        border = BorderStroke(0.8.dp, SurfaceBorder),
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.028f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Machined squircle icon dock with category accent tint & hairline border
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(dockShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.18f),
                                    accentColor.copy(alpha = 0.08f)
                                )
                            )
                        )
                        .border(0.8.dp, accentColor.copy(alpha = 0.34f), dockShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = tool.title,
                        tint = if (tool.isImplemented) accentColor else TextNeutralGray,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = tool.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (tool.isImplemented) TextPureWhite else TextNeutralGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Hardware specification micro-badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceRecessed)
                            .border(0.6.dp, SurfaceBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = tool.specTag,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            color = accentColor.copy(alpha = 0.92f),
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.height(7.dp))

                    Text(
                        text = tool.shortDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (tool.isImplemented) TextNeutralGray else TextMutedGray,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                if (tool.isImplemented) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(SurfaceControl)
                            .border(0.7.dp, SurfaceBorderHighlight.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TextNeutralGray,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.status_pending_integration),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMutedGray,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalFiveTabBottomBar(
    selectedTab: HomeTab,
    onTabSelected: (HomeTab) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("five_tab_bottom_bar"),
        color = OledBlack.copy(alpha = 0.96f),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalDivider(
                thickness = 0.8.dp,
                color = SurfaceBorder
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HomeTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) tab.accentColor.copy(alpha = 0.17f) else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "navPillBg_${tab.name}"
                    )
                    val pillBorder by animateColorAsState(
                        targetValue = if (isSelected) tab.accentColor.copy(alpha = 0.34f) else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "navPillBorder_${tab.name}"
                    )
                    val itemColor by animateColorAsState(
                        targetValue = if (isSelected) tab.accentColor else TextNeutralGray,
                        animationSpec = tween(durationMillis = 180),
                        label = "navItemFg_${tab.name}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = tab.accentColor.copy(alpha = 0.22f)),
                                onClick = {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onTabSelected(tab)
                                    }
                                }
                            )
                            .testTag("nav_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(50.dp)
                                    .height(30.dp)
                                    .clip(CircleShape)
                                    .background(pillColor)
                                    .border(0.7.dp, pillBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) tab.filledIcon else tab.icon,
                                    contentDescription = tab.label,
                                    tint = itemColor,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = itemColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
