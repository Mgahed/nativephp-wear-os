package com.mgahed.wearos

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.wear.tiles.TileService
import org.json.JSONArray
import org.json.JSONObject

data class WearTheme(
    val background: Long = 0xFF061510,
    val surface: Long = 0xFF0E2920,
    val primary: Long = 0xFF22C55E,
    val accent: Long = 0xFFF59E0B,
    val onSurface: Long = 0xFFF8FAFC,
    val muted: Long = 0xFF94A3B8,
)

data class WearListItem(
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val highlighted: Boolean = false,
    val action: String = "",
    val navigateTo: String = "",
    val payload: Map<String, Any> = emptyMap(),
)

data class WearDeckCard(
    val id: String,
    val title: String = "",
    val text: String = "",
    val subtitle: String = "",
    val count: Int = 1,
    val target: Int = 1,
    val mode: String = "decrement",
    val action: String = "card.tap",
    val payload: Map<String, Any> = emptyMap(),
)

data class WearScreen(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val type: String = "info",
    val body: String = "",
    val items: List<WearListItem> = emptyList(),
    val cards: List<WearDeckCard> = emptyList(),
    val count: Int = 0,
    val target: Int = 33,
    val action: String = "counter.increment",
    val label: String = "+1",
    val inMenu: Boolean = true,
    val targetBearing: Float = 0f,
    val targetLabel: String = "",
    val targetLat: Double? = null,
    val targetLng: Double? = null,
)

data class WearState(
    val appName: String,
    val theme: WearTheme,
    val screens: List<WearScreen>,
    val updatedAt: Long = 0L,
)

object WatchStateStore {
    private const val PREFS = "nativephp_wear_state"
    private const val KEY_JSON = "state_json"
    private const val KEY_UPDATED_AT = "updated_at"

    private val listeners = mutableSetOf<() -> Unit>()

    fun addListener(listener: () -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
    }

    fun removeListener(listener: () -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
    }

    fun save(context: Context, json: String, timestamp: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, json)
            .putLong(KEY_UPDATED_AT, timestamp)
            .apply()

        runCatching {
            TileService.getUpdater(context.applicationContext)
                .requestUpdate(NativeWearTileService::class.java)
        }

        val snapshot = synchronized(listeners) { listeners.toList() }
        Handler(Looper.getMainLooper()).post {
            snapshot.forEach { it() }
        }
    }

    fun load(context: Context): WearState {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_JSON, null) ?: loadAssetFallback(context)
        val updatedAt = prefs.getLong(KEY_UPDATED_AT, 0L)
        return parse(raw, updatedAt)
    }

    private fun loadAssetFallback(context: Context): String {
        return runCatching {
            context.assets.open("default_config.json").bufferedReader().use { it.readText() }
        }.getOrElse { "{}" }
    }

    private fun parse(raw: String, updatedAt: Long): WearState {
        val root = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
        val appName = root.optString("app_name", "NativePHP Watch")
        val themeObj = root.optJSONObject("theme") ?: JSONObject()

        val theme = WearTheme(
            background = parseColor(themeObj.optString("background"), 0xFF061510),
            surface = parseColor(themeObj.optString("surface"), 0xFF0E2920),
            primary = parseColor(themeObj.optString("primary"), 0xFF22C55E),
            accent = parseColor(themeObj.optString("accent"), 0xFFF59E0B),
            onSurface = parseColor(themeObj.optString("on_surface"), 0xFFF8FAFC),
            muted = parseColor(themeObj.optString("muted"), 0xFF94A3B8),
        )

        val screensArray = root.optJSONArray("screens") ?: JSONArray()
        val screens = buildList {
            for (i in 0 until screensArray.length()) {
                val obj = screensArray.optJSONObject(i) ?: continue
                val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                val items = buildList {
                    for (j in 0 until itemsArr.length()) {
                        val itemObj = itemsArr.optJSONObject(j) ?: continue
                        add(
                            WearListItem(
                                title = itemObj.optString("title", ""),
                                subtitle = itemObj.optString("subtitle", ""),
                                badge = itemObj.optString("badge", ""),
                                highlighted = itemObj.optBoolean("highlighted", false),
                                action = itemObj.optString("action", ""),
                                navigateTo = itemObj.optString("navigate_to", ""),
                                payload = jsonObjectToMap(itemObj.optJSONObject("payload")),
                            )
                        )
                    }
                }
                val cardsArr = obj.optJSONArray("cards") ?: JSONArray()
                val cards = buildList {
                    for (j in 0 until cardsArr.length()) {
                        val cardObj = cardsArr.optJSONObject(j) ?: continue
                        val targetVal = cardObj.optInt("target", 1).coerceAtLeast(1)
                        add(
                            WearDeckCard(
                                id = cardObj.optString("id", "card_$j"),
                                title = cardObj.optString("title", ""),
                                text = cardObj.optString("text", ""),
                                subtitle = cardObj.optString("subtitle", ""),
                                count = cardObj.optInt("count", targetVal).coerceAtLeast(0),
                                target = targetVal,
                                mode = cardObj.optString("mode", "decrement"),
                                action = cardObj.optString("action", "card.tap"),
                                payload = jsonObjectToMap(cardObj.optJSONObject("payload")),
                            )
                        )
                    }
                }
                add(
                    WearScreen(
                        id = obj.optString("id", "screen_$i"),
                        title = obj.optString("title", "Screen"),
                        subtitle = obj.optString("subtitle", ""),
                        type = obj.optString("type", "info"),
                        body = obj.optString("body", ""),
                        items = items,
                        cards = cards,
                        count = obj.optInt("count", 0),
                        target = obj.optInt("target", 33).coerceAtLeast(1),
                        action = obj.optString("action", "counter.increment"),
                        label = obj.optString("label", "+1"),
                        inMenu = obj.optBoolean("in_menu", true),
                        targetBearing = obj.optDouble("target_bearing", 0.0).toFloat(),
                        targetLabel = obj.optString("target_label", ""),
                        targetLat = if (obj.has("target_lat") && !obj.isNull("target_lat")) obj.optDouble("target_lat") else null,
                        targetLng = if (obj.has("target_lng") && !obj.isNull("target_lng")) obj.optDouble("target_lng") else null,
                    )
                )
            }
        }

        return WearState(
            appName = appName,
            theme = theme,
            screens = screens,
            updatedAt = updatedAt,
        )
    }

    private fun jsonObjectToMap(obj: JSONObject?): Map<String, Any> {
        if (obj == null) return emptyMap()
        val map = mutableMapOf<String, Any>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            if (v != null && v != JSONObject.NULL) {
                map[k] = v
            }
        }
        return map
    }

    private fun parseColor(hex: String, fallback: Long): Long {
        if (hex.isBlank()) return fallback
        val clean = hex.trim().removePrefix("#")
        return when (clean.length) {
            6 -> ("FF$clean").toLongOrNull(16) ?: fallback
            8 -> clean.toLongOrNull(16) ?: fallback
            else -> fallback
        }
    }
}
