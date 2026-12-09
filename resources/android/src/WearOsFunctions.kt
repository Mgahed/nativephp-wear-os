package com.mgahed.plugins.wearos

import android.content.Intent
import android.net.Uri
import androidx.fragment.app.FragmentActivity
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.nativephp.mobile.bridge.BridgeFunction
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object WearOsFunctions {

    internal const val STATE_PATH = "/nativephp/state"
    internal const val ACTION_PATH = "/nativephp/action"
    internal const val LAUNCH_PATH = "/nativephp/launch"

    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    internal var activityRef: WeakReference<FragmentActivity>? = null

    class SyncState(private val context: FragmentActivity) : BridgeFunction {
        override fun execute(parameters: Map<String, Any>): Map<String, Any> {
            activityRef = WeakReference(context)
            val appContext = context.applicationContext
            val payloadJson = toJsonObject(parameters["payload"]).toString()
            val timestamp = (parameters["timestamp"] as? Number)?.toLong() ?: System.currentTimeMillis()

            executor.execute {
                runCatching {
                    val request = PutDataMapRequest.create(STATE_PATH).apply {
                        dataMap.putString("json", payloadJson)
                        dataMap.putLong("timestamp", timestamp)
                    }.asPutDataRequest().setUrgent()

                    Wearable.getDataClient(appContext).putDataItem(request)

                    val bytes = payloadJson.toByteArray(Charsets.UTF_8)
                    Wearable.getNodeClient(appContext).connectedNodes.addOnSuccessListener { nodes ->
                        val msgClient = Wearable.getMessageClient(appContext)
                        for (node in nodes) {
                            msgClient.sendMessage(node.id, STATE_PATH, bytes)
                        }
                    }
                }
            }

            return mapOf("synced" to true, "timestamp" to timestamp)
        }
    }

    class SendMessage(private val context: FragmentActivity) : BridgeFunction {
        override fun execute(parameters: Map<String, Any>): Map<String, Any> {
            activityRef = WeakReference(context)
            val appContext = context.applicationContext
            val path = (parameters["path"] as? String)?.takeIf { it.startsWith("/") } ?: ACTION_PATH
            val payloadBytes = toJsonObject(parameters["payload"]).toString().toByteArray(Charsets.UTF_8)

            executor.execute {
                runCatching {
                    Wearable.getNodeClient(appContext).connectedNodes.addOnSuccessListener { nodes ->
                        val messageClient = Wearable.getMessageClient(appContext)
                        for (node in nodes) {
                            messageClient.sendMessage(node.id, path, payloadBytes)
                        }
                    }
                }
            }

            return mapOf("sent" to true)
        }
    }

    class GetConnectedNodes(private val context: FragmentActivity) : BridgeFunction {
        override fun execute(parameters: Map<String, Any>): Map<String, Any> {
            activityRef = WeakReference(context)
            return try {
                val nodes = Tasks.await(
                    Wearable.getNodeClient(context.applicationContext).connectedNodes,
                    5,
                    TimeUnit.SECONDS,
                )
                val mapped = nodes.map { node ->
                    mapOf(
                        "id" to node.id,
                        "displayName" to node.displayName,
                        "isNearby" to node.isNearby,
                    )
                }
                mapOf("nodes" to mapped)
            } catch (t: Throwable) {
                mapOf("nodes" to emptyList<Map<String, Any>>(), "error" to (t.message ?: "Failed to query nodes"))
            }
        }
    }

    class LaunchWatchApp(private val context: FragmentActivity) : BridgeFunction {
        override fun execute(parameters: Map<String, Any>): Map<String, Any> {
            activityRef = WeakReference(context)
            return try {
                val appContext = context.applicationContext
                val nodes = Tasks.await(Wearable.getNodeClient(appContext).connectedNodes, 5, TimeUnit.SECONDS)
                val messageClient = Wearable.getMessageClient(appContext)
                var sentCount = 0
                for (node in nodes) {
                    Tasks.await(messageClient.sendMessage(node.id, LAUNCH_PATH, ByteArray(0)), 5, TimeUnit.SECONDS)
                    sentCount++
                }

                if (sentCount == 0) {
                    // Fallback: open Wear companion / Play Store link if no nodes currently connected
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${appContext.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { appContext.startActivity(intent) }
                }

                mapOf("launched" to (sentCount > 0), "nodes" to sentCount)
            } catch (t: Throwable) {
                mapOf("launched" to false, "error" to (t.message ?: "Failed to launch watch app"))
            }
        }
    }

    class FlushPendingActions(private val context: FragmentActivity) : BridgeFunction {
        override fun execute(parameters: Map<String, Any>): Map<String, Any> {
            activityRef = WeakReference(context)
            val actions = PhoneWearListenerService.drainPendingActions(context.applicationContext)
            return mapOf("actions" to actions)
        }
    }

    private fun toJsonObject(value: Any?): JSONObject {
        return when (value) {
            is JSONObject -> value
            is Map<*, *> -> JSONObject().apply {
                for ((k, v) in value) {
                    if (k != null) put(k.toString(), toJsonValue(v))
                }
            }
            is String -> runCatching { JSONObject(value) }.getOrElse { JSONObject().put("value", value) }
            else -> JSONObject()
        }
    }

    private fun toJsonValue(value: Any?): Any? {
        return when (value) {
            null -> JSONObject.NULL
            is Map<*, *> -> toJsonObject(value)
            is Iterable<*> -> JSONArray().apply {
                for (item in value) put(toJsonValue(item))
            }
            is Array<*> -> JSONArray().apply {
                for (item in value) put(toJsonValue(item))
            }
            else -> value
        }
    }
}
