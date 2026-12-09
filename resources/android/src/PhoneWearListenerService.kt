package com.mgahed.plugins.wearos

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.nativephp.mobile.utils.NativeActionCoordinator
import org.json.JSONArray
import org.json.JSONObject

class PhoneWearListenerService : WearableListenerService() {

    companion object {
        internal const val PREFS_NAME = "nativephp_wear_pending"
        internal const val KEY_ACTIONS = "actions"

        internal fun enqueuePendingAction(context: Context, eventPayload: JSONObject) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existing = runCatching {
                JSONArray(prefs.getString(KEY_ACTIONS, "[]") ?: "[]")
            }.getOrElse { JSONArray() }
            existing.put(eventPayload)
            prefs.edit().putString(KEY_ACTIONS, existing.toString()).apply()
        }

        internal fun drainPendingActions(context: Context): List<Map<String, Any>> {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_ACTIONS, null) ?: return emptyList()
            prefs.edit().remove(KEY_ACTIONS).apply()

            val arr = runCatching { JSONArray(raw) }.getOrElse { return emptyList() }
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(jsonObjectToMap(obj))
                }
            }
        }

        private fun jsonObjectToMap(obj: JSONObject): Map<String, Any> {
            val map = mutableMapOf<String, Any>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.opt(key) ?: continue
                if (value == JSONObject.NULL) continue
                map[key] = when (value) {
                    is JSONObject -> jsonObjectToMap(value)
                    else -> value
                }
            }
            return map
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (!messageEvent.path.startsWith(WearOsFunctions.ACTION_PATH)) {
            super.onMessageReceived(messageEvent)
            return
        }

        val raw = messageEvent.data.toString(Charsets.UTF_8)
        val incoming = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
        val action = incoming.optString("action", messageEvent.path.removePrefix(WearOsFunctions.ACTION_PATH).trimStart('/'))
        val payload = incoming.optJSONObject("payload") ?: incoming

        val eventPayload = JSONObject().apply {
            put("action", action)
            put("payload", payload)
            put("sourceNodeId", messageEvent.sourceNodeId)
        }

        enqueuePendingAction(applicationContext, eventPayload)

        val activity = com.nativephp.mobile.ui.MainActivity.instance ?: WearOsFunctions.activityRef?.get()
        if (activity != null && !activity.isDestroyed) {
            Handler(Looper.getMainLooper()).post {
                NativeActionCoordinator.dispatchEvent(
                    activity,
                    "Mgahed\\NativeWearOs\\Events\\WatchActionReceived",
                    eventPayload.toString(),
                )
            }
        }
    }
}
