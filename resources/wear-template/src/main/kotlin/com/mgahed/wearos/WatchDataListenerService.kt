package com.mgahed.wearos

import android.content.Intent
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class WatchDataListenerService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == "/nativephp/state") {
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                val json = dataMap.getString("json") ?: continue
                val timestamp = dataMap.getLong("timestamp", System.currentTimeMillis())
                WatchStateStore.save(applicationContext, json, timestamp)
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            "/nativephp/state" -> {
                val json = messageEvent.data.toString(Charsets.UTF_8)
                if (json.isNotBlank()) {
                    WatchStateStore.save(applicationContext, json, System.currentTimeMillis())
                }
            }
            "/nativephp/launch" -> {
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
            }
            else -> super.onMessageReceived(messageEvent)
        }
    }
}
