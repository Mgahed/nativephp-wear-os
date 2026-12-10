package com.mgahed.wearos

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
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
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    internal var activePrimaryAction: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                WearApp(
                    onRegisterPrimaryAction = { action -> activePrimaryAction = action },
                )
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP && isPrimaryGestureKey(event.keyCode)) {
            activePrimaryAction?.let { trigger ->
                trigger()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isPrimaryGestureKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_SPACE ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            keyCode == KeyEvent.KEYCODE_HEADSETHOOK
    }
}

@Composable
private fun WearApp(
    onRegisterPrimaryAction: ((() -> Unit)?) -> Unit = {},
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(WatchStateStore.load(context)) }

    DisposableEffect(context) {
        val listener = { state = WatchStateStore.load(context) }
        WatchStateStore.addListener(listener)

        val appContext = context.applicationContext
        val dataListener = DataClient.OnDataChangedListener { events ->
            for (event in events) {
                if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == "/nativephp/state") {
                    val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                    val json = dataMap.getString("json") ?: continue
                    val ts = dataMap.getLong("timestamp", System.currentTimeMillis())
                    WatchStateStore.save(appContext, json, ts)
                }
            }
        }
        val msgListener = MessageClient.OnMessageReceivedListener { messageEvent ->
            if (messageEvent.path == "/nativephp/state") {
                val json = messageEvent.data.toString(Charsets.UTF_8)
                if (json.isNotBlank()) {
                    WatchStateStore.save(appContext, json, System.currentTimeMillis())
                }
            }
        }

        val dataClient = Wearable.getDataClient(appContext)
        val msgClient = Wearable.getMessageClient(appContext)
        dataClient.addListener(dataListener)
        msgClient.addListener(msgListener)

        onDispose {
            WatchStateStore.removeListener(listener)
            dataClient.removeListener(dataListener)
            msgClient.removeListener(msgListener)
        }
    }

    LaunchedEffect(context) {
        fetchExistingDataItem(context)
        sendActionToPhone(context, "sync.request", emptyMap())
    }

    val bgColor = Color(state.theme.background)
    val surfaceColor = Color(state.theme.surface)
    val primaryColor = Color(state.theme.primary)
    val accentColor = Color(state.theme.accent)
    val onSurfaceColor = Color(state.theme.onSurface)
    val mutedColor = Color(state.theme.muted)

    val navController = rememberSwipeDismissableNavController()

    SwipeDismissableNavHost(
        navController = navController,
        startDestination = "home",
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        composable("home") {
            val singleScreen = state.screens.singleOrNull()
            if (singleScreen != null) {
                ScreenScaffold(
                    screen = singleScreen,
                    surfaceColor = surfaceColor,
                    primaryColor = primaryColor,
                    accentColor = accentColor,
                    onSurfaceColor = onSurfaceColor,
                    mutedColor = mutedColor,
                    onNavigate = { targetId -> navController.navigate("screen/$targetId") },
                    onRegisterPrimaryAction = onRegisterPrimaryAction,
                    onSendAction = { action, payload ->
                        sendActionToPhone(context, action, payload)
                    },
                )
            } else {
                val listState = rememberScalingLazyListState()
                Scaffold(
                    timeText = { TimeText() },
                    vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
                    positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
                ) {
                    ScalingLazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .rotaryScroll(listState),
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

                        items(state.screens.filter { it.inMenu }, key = { it.id }) { screen ->
                            Chip(
                                onClick = { navController.navigate("screen/${screen.id}") },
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

                        item {
                            Chip(
                                onClick = { sendActionToPhone(context, "sync.request", emptyMap()) },
                                label = { Text("Sync Now", color = mutedColor) },
                                colors = ChipDefaults.chipColors(backgroundColor = surfaceColor),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        composable("screen/{screenId}") { backStackEntry ->
            val screenId = backStackEntry.arguments?.getString("screenId")
            val screen = state.screens.firstOrNull { it.id == screenId }
            if (screen != null) {
                ScreenScaffold(
                    screen = screen,
                    surfaceColor = surfaceColor,
                    primaryColor = primaryColor,
                    accentColor = accentColor,
                    onSurfaceColor = onSurfaceColor,
                    mutedColor = mutedColor,
                    onNavigate = { targetId -> navController.navigate("screen/$targetId") },
                    onRegisterPrimaryAction = onRegisterPrimaryAction,
                    onSendAction = { action, payload ->
                        sendActionToPhone(context, action, payload)
                    },
                )
            }
        }
    }
}

@Composable
private fun ScreenScaffold(
    screen: WearScreen,
    surfaceColor: Color,
    primaryColor: Color,
    accentColor: Color,
    onSurfaceColor: Color,
    mutedColor: Color,
    onNavigate: (String) -> Unit,
    onRegisterPrimaryAction: ((() -> Unit)?) -> Unit,
    onSendAction: (String, Map<String, Any>) -> Unit,
) {
    val listState = rememberScalingLazyListState()
    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = {
            if (screen.type != "counter" && screen.type != "deck" && screen.type != "compass") {
                PositionIndicator(scalingLazyListState = listState)
            }
        },
    ) {
        ScreenDetailView(
            screen = screen,
            surfaceColor = surfaceColor,
            primaryColor = primaryColor,
            accentColor = accentColor,
            onSurfaceColor = onSurfaceColor,
            mutedColor = mutedColor,
            listState = listState,
            onNavigate = onNavigate,
            onRegisterPrimaryAction = onRegisterPrimaryAction,
            onSendAction = onSendAction,
        )
    }
}

@Composable
private fun Modifier.rotaryScroll(listState: ScalingLazyListState): Modifier {
    val focusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    return this
        .onRotaryScrollEvent { event ->
            coroutineScope.launch {
                listState.scrollBy(event.verticalScrollPixels)
            }
            true
        }
        .focusRequester(focusRequester)
        .focusable()
}

@Composable
private fun ScreenDetailView(
    screen: WearScreen,
    surfaceColor: Color,
    primaryColor: Color,
    accentColor: Color,
    onSurfaceColor: Color,
    mutedColor: Color,
    listState: ScalingLazyListState,
    onNavigate: (String) -> Unit,
    onRegisterPrimaryAction: ((() -> Unit)?) -> Unit,
    onSendAction: (String, Map<String, Any>) -> Unit,
) {
    when (screen.type) {
        "deck" -> {
            DeckScreenView(
                screen = screen,
                surfaceColor = surfaceColor,
                primaryColor = primaryColor,
                accentColor = accentColor,
                onSurfaceColor = onSurfaceColor,
                mutedColor = mutedColor,
                onRegisterPrimaryAction = onRegisterPrimaryAction,
                onSendAction = onSendAction,
            )
        }

        "compass" -> {
            CompassScreenView(
                screen = screen,
                surfaceColor = surfaceColor,
                primaryColor = primaryColor,
                accentColor = accentColor,
                onSurfaceColor = onSurfaceColor,
                mutedColor = mutedColor,
            )
        }

        "counter" -> {
            var localCount by remember(screen.id, screen.count) { mutableIntStateOf(screen.count) }
            val progress = (localCount.toFloat() / screen.target.toFloat()).coerceIn(0f, 1f)
            val triggerCount = {
                localCount += 1
                onSendAction(screen.action, mapOf("screen_id" to screen.id, "count" to localCount))
            }
            val buttonFocus = remember { FocusRequester() }

            DisposableEffect(screen.id) {
                onRegisterPrimaryAction(triggerCount)
                onDispose { onRegisterPrimaryAction(null) }
            }
            LaunchedEffect(screen.id) {
                runCatching { buttonFocus.requestFocus() }
            }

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
                        onClick = triggerCount,
                        colors = ButtonDefaults.buttonColors(backgroundColor = primaryColor),
                        modifier = Modifier
                            .focusRequester(buttonFocus)
                            .focusable()
                            .semantics {
                                role = Role.Button
                                contentDescription = screen.label
                            },
                    ) {
                        Text(text = screen.label, color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        "list" -> {
            ScalingLazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .rotaryScroll(listState),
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
                        onClick = {
                            if (item.navigateTo.isNotBlank()) {
                                onNavigate(item.navigateTo)
                            } else if (item.action.isNotBlank()) {
                                onSendAction(item.action, item.payload)
                            }
                        },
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
            }
        }

        else -> {
            ScalingLazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .rotaryScroll(listState),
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
            }
        }
    }
}

@Composable
private fun DeckScreenView(
    screen: WearScreen,
    surfaceColor: Color,
    primaryColor: Color,
    accentColor: Color,
    onSurfaceColor: Color,
    mutedColor: Color,
    onRegisterPrimaryAction: ((() -> Unit)?) -> Unit,
    onSendAction: (String, Map<String, Any>) -> Unit,
) {
    if (screen.cards.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = screen.title, color = mutedColor, fontSize = 13.sp)
        }
        return
    }

    val firstIncompleteIndex = remember(screen.id, screen.cards) {
        val idx = screen.cards.indexOfFirst { card ->
            if (card.mode == "decrement") card.count > 0 else card.count < card.target
        }
        if (idx >= 0) idx else 0
    }
    val pagerState = rememberPagerState(initialPage = firstIncompleteIndex, pageCount = { screen.cards.size })
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(screen.id, firstIncompleteIndex) {
        if (pagerState.currentPage != firstIncompleteIndex) {
            val currentCard = screen.cards.getOrNull(pagerState.currentPage)
            val currentDone = currentCard != null &&
                if (currentCard.mode == "decrement") currentCard.count <= 0 else currentCard.count >= currentCard.target
            if (currentDone) {
                pagerState.scrollToPage(firstIncompleteIndex)
            }
        }
    }

    VerticalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
    ) { pageIndex ->
        val card = screen.cards[pageIndex]
        var localCount by remember(card.id, card.count) { mutableIntStateOf(card.count) }
        val isDone = if (card.mode == "decrement") localCount <= 0 else localCount >= card.target
        val triggerCardCount = {
            if (!isDone) {
                val nextCount = if (card.mode == "decrement") (localCount - 1).coerceAtLeast(0) else localCount + 1
                localCount = nextCount
                val mergedPayload = card.payload.toMutableMap().apply {
                    put("card_id", card.id)
                    put("count", nextCount)
                }
                onSendAction(card.action, mergedPayload)

                val finishedNow = if (card.mode == "decrement") nextCount <= 0 else nextCount >= card.target
                if (finishedNow && pageIndex + 1 < screen.cards.size) {
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(pageIndex + 1)
                    }
                }
            }
        }
        val buttonFocus = remember(card.id) { FocusRequester() }

        if (pagerState.currentPage == pageIndex) {
            DisposableEffect(card.id, pagerState.currentPage) {
                onRegisterPrimaryAction(triggerCardCount)
                onDispose { onRegisterPrimaryAction(null) }
            }
            LaunchedEffect(card.id, pagerState.currentPage) {
                runCatching { buttonFocus.requestFocus() }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "${pageIndex + 1} / ${screen.cards.size}" +
                    if (card.title.isNotBlank()) " • ${card.title}" else "",
                color = accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter,
            ) {
                Text(
                    text = card.text,
                    color = onSurfaceColor,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Button(
                onClick = triggerCardCount,
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = if (isDone) surfaceColor else primaryColor,
                ),
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(36.dp)
                    .focusRequester(buttonFocus)
                    .focusable()
                    .semantics {
                        role = Role.Button
                        contentDescription = if (isDone) "Done" else "$localCount / ${card.target}"
                    },
            ) {
                Text(
                    text = if (isDone) "✓" else "$localCount / ${card.target}",
                    color = if (isDone) primaryColor else Color.Black,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun CompassScreenView(
    screen: WearScreen,
    surfaceColor: Color,
    primaryColor: Color,
    accentColor: Color,
    onSurfaceColor: Color,
    mutedColor: Color,
) {
    val context = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(0f) }
    var liveBearing by remember(screen.id, screen.targetBearing) { mutableFloatStateOf(screen.targetBearing) }
    var liveLabel by remember(screen.id, screen.targetLabel) { mutableStateOf(screen.targetLabel) }

    val hasCoords = screen.targetLat != null && screen.targetLng != null
    var hasLocationPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPerm = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    LaunchedEffect(hasCoords, hasLocationPerm) {
        if (hasCoords && !hasLocationPerm) {
            permLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                )
            )
        }
    }

    DisposableEffect(context, hasCoords, hasLocationPerm, screen.targetLat, screen.targetLng) {
        if (!hasCoords || !hasLocationPerm) {
            return@DisposableEffect onDispose {}
        }

        val destLat = screen.targetLat!!
        val destLng = screen.targetLng!!
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

        fun applyLocation(loc: Location?) {
            if (loc == null) return
            liveBearing = bearingDegrees(loc.latitude, loc.longitude, destLat, destLng)
            val km = distanceKm(loc.latitude, loc.longitude, destLat, destLng)
            liveLabel = "${km.roundToInt()} km"
        }

        @SuppressLint("MissingPermission")
        val listener = LocationListener { loc -> applyLocation(loc) }

        if (locationManager != null) {
            runCatching {
                @SuppressLint("MissingPermission")
                val lastGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                @SuppressLint("MissingPermission")
                val lastNet = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                applyLocation(lastGps ?: lastNet)

                if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    @SuppressLint("MissingPermission")
                    locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        5000L,
                        50f,
                        listener,
                        Looper.getMainLooper(),
                    )
                }
                if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    @SuppressLint("MissingPermission")
                    locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        5000L,
                        50f,
                        listener,
                        Looper.getMainLooper(),
                    )
                }
            }
        }

        onDispose {
            runCatching { locationManager?.removeUpdates(listener) }
        }
    }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            private val rotationMatrix = FloatArray(9)
            private val orientation = FloatArray(3)
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientation)
                val deg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                azimuth = deg
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensorManager != null && rotationSensor != null) {
            sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    val relativeAngle = ((liveBearing - azimuth + 540f) % 360f) - 180f
    val aligned = abs(relativeAngle) <= 10f
    val arrowColor = if (aligned) primaryColor else accentColor

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(
                color = surfaceColor,
                radius = radius - 6f,
            )
            rotate(degrees = relativeAngle, pivot = center) {
                val arrowPath = Path().apply {
                    moveTo(center.x, center.y - radius * 0.62f)
                    lineTo(center.x - 16f, center.y - radius * 0.2f)
                    lineTo(center.x + 16f, center.y - radius * 0.2f)
                    close()
                }
                drawPath(path = arrowPath, color = arrowColor)
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = screen.title,
                color = arrowColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${liveBearing.toInt()}°",
                color = onSurfaceColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (liveLabel.isNotBlank()) {
                Text(
                    text = liveLabel,
                    color = mutedColor,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun bearingDegrees(fromLat: Double, fromLng: Double, toLat: Double, toLng: Double): Float {
    val phi1 = Math.toRadians(fromLat)
    val phi2 = Math.toRadians(toLat)
    val dLambda = Math.toRadians(toLng - fromLng)
    val y = sin(dLambda) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
    val deg = (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    return deg.toFloat()
}

private fun distanceKm(fromLat: Double, fromLng: Double, toLat: Double, toLng: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(toLat - fromLat)
    val dLng = Math.toRadians(toLng - fromLng)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(fromLat)) * cos(Math.toRadians(toLat)) *
        sin(dLng / 2) * sin(dLng / 2)
    return 2 * r * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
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
