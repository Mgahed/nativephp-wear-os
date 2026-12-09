package com.mgahed.wearos

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.ModifiersBuilders.Clickable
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

        val titleText = Text.Builder(context, primaryScreen?.title ?: state.appName)
            .setTypography(Typography.TYPOGRAPHY_CAPTION1)
            .setColor(argb(theme.accent.toInt()))
            .build()

        val contentColumn = Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)

        if (primaryScreen != null) {
            if (primaryScreen.subtitle.isNotBlank()) {
                contentColumn.addContent(
                    Text.Builder(context, primaryScreen.subtitle)
                        .setTypography(Typography.TYPOGRAPHY_TITLE3)
                        .setColor(argb(theme.onSurface.toInt()))
                        .setMaxLines(1)
                        .build()
                )
                contentColumn.addContent(Spacer.Builder().setHeight(dp(6f)).build())
            }

            when (primaryScreen.type) {
                "list" -> {
                    primaryScreen.items.take(3).forEach { item ->
                        val row = Row.Builder()
                            .setWidth(wrap())
                            .addContent(
                                Text.Builder(context, item.title)
                                    .setTypography(Typography.TYPOGRAPHY_BODY2)
                                    .setColor(argb(theme.muted.toInt()))
                                    .build()
                            )
                        if (item.badge.isNotBlank()) {
                            row.addContent(Spacer.Builder().setWidth(dp(8f)).build())
                            row.addContent(
                                Text.Builder(context, item.badge)
                                    .setTypography(Typography.TYPOGRAPHY_BODY2)
                                    .setColor(argb(theme.primary.toInt()))
                                    .build()
                            )
                        }
                        contentColumn.addContent(row.build())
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

        val actionChip = CompactChip.Builder(context, state.appName, openAppClickable, deviceParams)
            .setChipColors(ChipColors(argb(theme.surface.toInt()), argb(theme.onSurface.toInt())))
            .build()

        return PrimaryLayout.Builder(deviceParams)
            .setResponsiveContentInsetEnabled(true)
            .setPrimaryLabelTextContent(titleText)
            .setContent(contentColumn.build())
            .setPrimaryChipContent(actionChip)
            .build()
    }
}
