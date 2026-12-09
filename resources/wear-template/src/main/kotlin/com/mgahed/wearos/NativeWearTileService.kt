package com.mgahed.wearos

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.weight
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.ModifiersBuilders.Background
import androidx.wear.protolayout.ModifiersBuilders.Border
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ModifiersBuilders.Corner
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ModifiersBuilders.Padding
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.ChipColors
import androidx.wear.protolayout.material.CompactChip
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

class NativeWearTileService : TileService() {

    companion object {
        private const val RESOURCES_VERSION = "1"
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val state = WatchStateStore.load(applicationContext)
        val deviceParams = requestParams.deviceConfiguration

        val layout = buildTileLayout(applicationContext, state, deviceParams)
        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(layout).build())
                    .build()
            )
            .build()

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(15 * 60 * 1000L)
            .setTileTimeline(timeline)
            .build()

        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> {
        return Futures.immediateFuture(
            ResourceBuilders.Resources.Builder()
                .setVersion(RESOURCES_VERSION)
                .build()
        )
    }

    private fun buildTileLayout(
        context: Context,
        state: WearState,
        deviceParams: DeviceParametersBuilders.DeviceParameters,
    ): LayoutElementBuilders.LayoutElement {
        val primaryScreen = state.screens.firstOrNull()
        val theme = state.theme

        val openAppClickable = Clickable.Builder()
            .setId("open_app")
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(context.packageName)
                            .setClassName(MainActivity::class.java.name)
                            .build()
                    )
                    .build()
            )
            .build()

        val headerLabel = if (primaryScreen != null && primaryScreen.subtitle.isNotBlank()) {
            primaryScreen.subtitle
        } else {
            primaryScreen?.title ?: state.appName
        }

        val titleText = Text.Builder(context, headerLabel)
            .setTypography(Typography.TYPOGRAPHY_CAPTION1)
            .setColor(argb(theme.accent.toInt()))
            .setMaxLines(1)
            .build()

        val contentColumn = Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)

        if (primaryScreen != null) {
            when (primaryScreen.type) {
                "list" -> {
                    val items = primaryScreen.items.take(6)
                    if (items.size <= 3) {
                        items.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                contentColumn.addContent(Spacer.Builder().setHeight(dp(4f)).build())
                            }
                            contentColumn.addContent(buildItemCard(context, item, theme, openAppClickable))
                        }
                    } else {
                        // Smart 2-column grid (up to 3 rows = 6 items) for round watch screens
                        val rows = items.chunked(2)
                        rows.forEachIndexed { rowIdx, pair ->
                            if (rowIdx > 0) {
                                contentColumn.addContent(Spacer.Builder().setHeight(dp(4f)).build())
                            }
                            val rowBuilder = Row.Builder()
                                .setWidth(expand())
                            pair.forEachIndexed { colIdx, item ->
                                if (colIdx > 0) {
                                    rowBuilder.addContent(Spacer.Builder().setWidth(dp(4f)).build())
                                }
                                rowBuilder.addContent(
                                    Box.Builder()
                                        .setWidth(weight(1f))
                                        .addContent(buildItemCard(context, item, theme, openAppClickable))
                                        .build()
                                )
                            }
                            if (pair.size == 1) {
                                rowBuilder.addContent(Spacer.Builder().setWidth(dp(4f)).build())
                                rowBuilder.addContent(Box.Builder().setWidth(weight(1f)).build())
                            }
                            contentColumn.addContent(rowBuilder.build())
                        }
                    }
                }
                "counter" -> {
                    contentColumn.addContent(
                        Text.Builder(context, "${primaryScreen.count} / ${primaryScreen.target}")
                            .setTypography(Typography.TYPOGRAPHY_DISPLAY3)
                            .setColor(argb(theme.primary.toInt()))
                            .build()
                    )
                }
                else -> {
                    if (primaryScreen.body.isNotBlank()) {
                        contentColumn.addContent(
                            Text.Builder(context, primaryScreen.body)
                                .setTypography(Typography.TYPOGRAPHY_BODY2)
                                .setColor(argb(theme.onSurface.toInt()))
                                .setMaxLines(2)
                                .build()
                        )
                    }
                }
            }
        } else {
            contentColumn.addContent(
                Text.Builder(context, state.appName)
                    .setTypography(Typography.TYPOGRAPHY_BODY1)
                    .setColor(argb(theme.onSurface.toInt()))
                    .build()
            )
        }

        val actionChip = CompactChip.Builder(context, primaryScreen?.title ?: state.appName, openAppClickable, deviceParams)
            .setChipColors(ChipColors(argb(theme.surface.toInt()), argb(theme.onSurface.toInt())))
            .build()

        return PrimaryLayout.Builder(deviceParams)
            .setResponsiveContentInsetEnabled(true)
            .setPrimaryLabelTextContent(titleText)
            .setContent(contentColumn.build())
            .setPrimaryChipContent(actionChip)
            .build()
    }

    private fun buildItemCard(
        context: Context,
        item: WearListItem,
        theme: WearTheme,
        clickable: Clickable,
    ): LayoutElementBuilders.LayoutElement {
        val isHighlighted = item.subtitle.isNotBlank()
        val modifiers = Modifiers.Builder()
            .setClickable(clickable)
            .setBackground(
                Background.Builder()
                    .setColor(argb(theme.surface.toInt()))
                    .setCorner(Corner.Builder().setRadius(dp(10f)).build())
                    .build()
            )
            .setPadding(
                Padding.Builder()
                    .setStart(dp(6f))
                    .setEnd(dp(6f))
                    .setTop(dp(4f))
                    .setBottom(dp(4f))
                    .build()
            )

        if (isHighlighted) {
            modifiers.setBorder(
                Border.Builder()
                    .setWidth(dp(1.2f))
                    .setColor(argb(theme.primary.toInt()))
                    .build()
            )
        }

        val inner = Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .addContent(
                Text.Builder(context, item.title)
                    .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                    .setColor(argb((if (isHighlighted) theme.primary else theme.muted).toInt()))
                    .setMaxLines(1)
                    .build()
            )

        if (item.badge.isNotBlank()) {
            inner.addContent(
                Text.Builder(context, item.badge)
                    .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                    .setColor(argb((if (isHighlighted) theme.accent else theme.onSurface).toInt()))
                    .setMaxLines(1)
                    .build()
            )
        }

        return Box.Builder()
            .setWidth(expand())
            .setModifiers(modifiers.build())
            .addContent(inner.build())
            .build()
    }
}
