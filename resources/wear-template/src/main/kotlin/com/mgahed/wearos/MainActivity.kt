package com.mgahed.wearos

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Card
import androidx.wear.compose.material.CardDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                WearApp()
            }
        }
    }
}

@Composable
private fun WearApp() {
    val context = LocalContext.current
    var state by remember { mutableStateOf(WatchStateStore.load(context)) }
    var selectedScreenId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(context) {
        val listener = { state = WatchStateStore.load(context) }
        WatchStateStore.addListener(listener)
        onDispose { WatchStateStore.removeListener(listener) }
    }

    LaunchedEffect(context) {
        fetchExistingDataItem(context)
        sendActionToPhone(context, "sync.request", emptyMap())
    }

    val activeScreen = state.screens.firstOrNull { it.id == selectedScreenId }
        ?: state.screens.singleOrNull()

    val bgColor = Color(state.theme.background)
    val surfaceColor = Color(state.theme.surface)
    val primaryColor = Color(state.theme.primary)
    val accentColor = Color(state.theme.accent)
    val onSurfaceColor = Color(state.theme.onSurface)
    val mutedColor = Color(state.theme.muted)

    val listState = rememberScalingLazyListState()

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        if (activeScreen != null) {
            ScreenDetailView(
                screen = activeScreen,
                canGoBack = state.screens.size > 1,
                onBack = { selectedScreenId = null },
                surfaceColor = surfaceColor,
                primaryColor = primaryColor,
                accentColor = accentColor,
                onSurfaceColor = onSurfaceColor,
                mutedColor = mutedColor,
                listState = listState,
                onSendAction = { action, payload ->
                    sendActionToPhone(context, action, payload)
                },
            )
        } else {
            ScalingLazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    Text(
                        text = state.appName,
                        color = accentColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                    )
                }

                items(state.screens, key = { it.id }) { screen ->
                    Chip(
                        onClick = { selectedScreenId = screen.id },
                        label = {
                            Text(
                                text = screen.title,
                                color = onSurfaceColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        secondaryLabel = if (screen.subtitle.isNotBlank()) {
                            {
                                Text(
                                    text = screen.subtitle,
                                    color = mutedColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else null,
                        colors = ChipDefaults.chipColors(backgroundColor = surfaceColor),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenDetailView(
    screen: WearScreen,
    canGoBack: Boolean,
    onBack: () -> Unit,
    surfaceColor: Color,
    primaryColor: Color,
    accentColor: Color,
    onSurfaceColor: Color,
    mutedColor: Color,
    listState: androidx.wear.compose.foundation.lazy.ScalingLazyListState,
    onSendAction: (String, Map<String, Any>) -> Unit,
) {
    when (screen.type) {
        "counter" -> {
            var localCount by remember(screen.id, screen.count) { mutableIntStateOf(screen.count) }
            val progress = (localCount.toFloat() / screen.target.toFloat()).coerceIn(0f, 1f)

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                    indicatorColor = primaryColor,
                    trackColor = surfaceColor,
                    strokeWidth = 6.dp,
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    Text(
                        text = screen.title,
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$localCount / ${screen.target}",
                        color = onSurfaceColor,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            localCount += 1
                            onSendAction(screen.action, mapOf("screen_id" to screen.id, "count" to localCount))
                        },
                        colors = ButtonDefaults.buttonColors(backgroundColor = primaryColor),
                    ) {
                        Text(text = screen.label, color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    if (canGoBack) {
                        Spacer(Modifier.height(4.dp))
                        Chip(
                            onClick = onBack,
                            label = { Text("Back", fontSize = 11.sp, color = mutedColor) },
                            colors = ChipDefaults.chipColors(backgroundColor = Color.Transparent),
                        )
                    }
                }
            }
        }

        "list" -> {
            ScalingLazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    Text(
                        text = screen.title,
                        color = accentColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                items(screen.items) { item ->
                    Card(
                        onClick = {},
                        backgroundPainter = CardDefaults.cardBackgroundPainter(
                            startBackgroundColor = surfaceColor,
                            endBackgroundColor = surfaceColor,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = item.title, color = onSurfaceColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                if (item.subtitle.isNotBlank()) {
                                    Text(text = item.subtitle, color = mutedColor, fontSize = 11.sp)
                                }
                            }
                            if (item.badge.isNotBlank()) {
                                Text(text = item.badge, color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (canGoBack) {
                    item {
                        Chip(
                            onClick = onBack,
                            label = { Text("Back", color = onSurfaceColor) },
                            colors = ChipDefaults.chipColors(backgroundColor = surfaceColor),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    item {
                        Chip(
                            onClick = { onSendAction("sync.request", emptyMap()) },
                            label = { Text("Sync Now", color = onSurfaceColor) },
                            colors = ChipDefaults.chipColors(backgroundColor = surfaceColor),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        else -> {
            ScalingLazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    Text(
                        text = screen.title,
                        color = accentColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (screen.subtitle.isNotBlank()) {
                    item {
                        Text(
                            text = screen.subtitle,
                            color = primaryColor,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (screen.body.isNotBlank()) {
                    item {
                        Text(
                            text = screen.body,
                            color = onSurfaceColor,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (canGoBack) {
                    item {
                        Chip(
                            onClick = onBack,
                            label = { Text("Back", color = onSurfaceColor) },
                            colors = ChipDefaults.chipColors(backgroundColor = surfaceColor),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    item {
                        Chip(
                            onClick = { onSendAction("sync.request", emptyMap()) },
                            label = { Text("Sync Now", color = onSurfaceColor) },
                            colors = ChipDefaults.chipColors(backgroundColor = surfaceColor),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

private fun fetchExistingDataItem(context: Context) {
    val appContext = context.applicationContext
    Wearable.getDataClient(appContext)
        .getDataItems(Uri.parse("wear://*/nativephp/state"))
        .addOnSuccessListener { buffer ->
            try {
                for (item in buffer) {
                    val dataMap = DataMapItem.fromDataItem(item).dataMap
                    val json = dataMap.getString("json") ?: continue
                    val timestamp = dataMap.getLong("timestamp", System.currentTimeMillis())
                    WatchStateStore.save(appContext, json, timestamp)
                }
            } finally {
                buffer.release()
            }
        }
}

private fun sendActionToPhone(context: Context, action: String, payload: Map<String, Any>) {
    val body = JSONObject().apply {
        put("action", action)
        put("payload", JSONObject(payload))
    }.toString().toByteArray(Charsets.UTF_8)

    val appContext = context.applicationContext
    Wearable.getNodeClient(appContext).connectedNodes.addOnSuccessListener { nodes ->
        val messageClient = Wearable.getMessageClient(appContext)
        for (node in nodes) {
            messageClient.sendMessage(node.id, "/nativephp/action", body)
        }
    }
}
