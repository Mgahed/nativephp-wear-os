package com.mgahed.plugins.wearos

import android.os.Handler
import android.os.Looper
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.nativephp.mobile.utils.NativeActionCoordinator
import org.json.JSONObject

class PhoneWearListenerService : WearableListenerService() {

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

        val activity = WearOsFunctions.activityRef?.get() ?: return
        Handler(Looper.getMainLooper()).post {
            NativeActionCoordinator.dispatchEvent(
                activity,
                "Mgahed\\NativeWearOs\\Events\\WatchActionReceived",
                eventPayload.toString(),
            )
        }
    }
}
