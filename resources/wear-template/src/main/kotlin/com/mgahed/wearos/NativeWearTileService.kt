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

        val contentColumn = Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .addContent(
                Text.Builder(context, headerLabel)
                    .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                    .setColor(argb(theme.accent.toInt()))
                    .setMaxLines(1)
                    .build()
            )
            .addContent(Spacer.Builder().setHeight(dp(5f)).build())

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
                        // Compact 2-column grid (up to 3 rows = 6 items) sized to fit round watch screens
                        val rows = items.chunked(2)
                        rows.forEachIndexed { rowIdx, pair ->
                            if (rowIdx > 0) {
                                contentColumn.addContent(Spacer.Builder().setHeight(dp(3f)).build())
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
                                .setMaxLines(3)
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

        val rootModifiers = Modifiers.Builder()
            .setClickable(openAppClickable)
            .setBackground(
                Background.Builder()
                    .setColor(argb(theme.background.toInt()))
                    .build()
            )
            .setPadding(
                Padding.Builder()
                    .setStart(dp(18f))
                    .setEnd(dp(18f))
                    .setTop(dp(16f))
                    .setBottom(dp(16f))
                    .build()
            )
            .build()

        return Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(rootModifiers)
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .addContent(contentColumn.build())
            .build()
    }

    private fun buildItemCard(
        context: Context,
        item: WearListItem,
        theme: WearTheme,
        clickable: Clickable,
    ): LayoutElementBuilders.LayoutElement {
        val isHighlighted = item.highlighted || item.subtitle.isNotBlank()
        val bgColor = if (isHighlighted) {
            ((theme.primary.toInt() and 0x00FFFFFF) or 0x33000000)
        } else {
            theme.surface.toInt()
        }

        val modifiers = Modifiers.Builder()
            .setClickable(clickable)
            .setBackground(
                Background.Builder()
                    .setColor(argb(bgColor))
                    .setCorner(Corner.Builder().setRadius(dp(9f)).build())
                    .build()
            )
            .setPadding(
                Padding.Builder()
                    .setStart(dp(4f))
                    .setEnd(dp(4f))
                    .setTop(dp(3f))
                    .setBottom(dp(3f))
                    .build()
            )

        if (isHighlighted) {
            modifiers.setBorder(
                Border.Builder()
                    .setWidth(dp(1.4f))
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
                    .setTypography(Typography.TYPOGRAPHY_CAPTION2)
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
