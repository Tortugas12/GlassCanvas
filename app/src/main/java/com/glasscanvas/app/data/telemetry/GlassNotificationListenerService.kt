package com.glasscanvas.app.data.telemetry

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationItem(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val isClearable: Boolean,
    val rank: Int = Int.MAX_VALUE
)

data class NotificationGroup(
    val packageName: String,
    val appLabel: String,
    val topRank: Int,
    val items: List<NotificationItem>
) {
    val count: Int get() = items.size
}

object NotificationRankingEngine {
    /**
     * Sorts [items] strictly by NotificationListenerService.RankingMap rank (ascending; lower rank
     * is higher system priority), falling back to newest postTime when unranked, then groups by
     * package while preserving the highest-priority group order.
     */
    fun rankAndGroup(
        items: List<NotificationItem>,
        rankByKey: Map<String, Int>
    ): List<NotificationGroup> {
        val ranked = items
            .map { item ->
                val resolvedRank = rankByKey[item.key] ?: Int.MAX_VALUE
                item.copy(rank = resolvedRank)
            }
            .sortedWith(
                compareBy<NotificationItem> { it.rank }
                    .thenByDescending { it.postTime }
                    .thenBy { it.key }
            )

        val grouped = LinkedHashMap<String, MutableList<NotificationItem>>()
        for (item in ranked) {
            grouped.getOrPut(item.packageName) { mutableListOf() }.add(item)
        }

        return grouped.entries.map { (pkg, groupItems) ->
            val top = groupItems.first()
            NotificationGroup(
                packageName = pkg,
                appLabel = top.appLabel.ifBlank { pkg },
                topRank = top.rank,
                items = groupItems
            )
        }.sortedWith(
            compareBy<NotificationGroup> { it.topRank }
                .thenByDescending { it.items.firstOrNull()?.postTime ?: 0L }
        )
    }
}

object NotificationStore {
    private val _groupsFlow = MutableStateFlow<List<NotificationGroup>>(emptyList())
    val groupsFlow: StateFlow<List<NotificationGroup>> = _groupsFlow.asStateFlow()

    private val _isConnectedFlow = MutableStateFlow(false)
    val isConnectedFlow: StateFlow<Boolean> = _isConnectedFlow.asStateFlow()

    private val pendingIntents = ConcurrentHashMap<String, PendingIntent>()

    @Volatile
    private var serviceRef: WeakReference<GlassNotificationListenerService>? = null

    internal fun attach(service: GlassNotificationListenerService) {
        serviceRef = WeakReference(service)
        _isConnectedFlow.value = true
    }

    internal fun detach() {
        serviceRef = null
        _isConnectedFlow.value = false
        pendingIntents.clear()
        _groupsFlow.value = emptyList()
    }

    internal fun updateSnapshot(
        groups: List<NotificationGroup>,
        intents: Map<String, PendingIntent>
    ) {
        pendingIntents.clear()
        pendingIntents.putAll(intents)
        _groupsFlow.value = groups
    }

    fun getContentIntent(key: String): PendingIntent? = pendingIntents[key]

    fun dismissOne(key: String) {
        serviceRef?.get()?.dismissNotificationByKey(key)
    }

    fun dismissGroup(packageName: String) {
        serviceRef?.get()?.dismissPackageGroup(packageName)
    }

    fun clearAll() {
        serviceRef?.get()?.clearAllClearable()
    }
}

class GlassNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationStore.attach(this)
        refreshActiveNotifications(currentRanking)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NotificationStore.detach()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        refreshActiveNotifications(rankingMap ?: currentRanking)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        refreshActiveNotifications(rankingMap ?: currentRanking)
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) {
        refreshActiveNotifications(rankingMap ?: currentRanking)
    }

    internal fun dismissNotificationByKey(key: String) {
        runCatching { cancelNotification(key) }
    }

    internal fun dismissPackageGroup(packageName: String) {
        val matchingKeys = NotificationStore.groupsFlow.value
            .firstOrNull { it.packageName == packageName }
            ?.items
            ?.filter { it.isClearable }
            ?.map { it.key }
            .orEmpty()
        matchingKeys.forEach { key -> runCatching { cancelNotification(key) } }
    }

    internal fun clearAllClearable() {
        runCatching { cancelAllNotifications() }
    }

    private fun refreshActiveNotifications(rankingMap: RankingMap?) {
        val active = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val rankByKey = HashMap<String, Int>(active.size)
        if (rankingMap != null) {
            val ranking = Ranking()
            for (sbn in active) {
                if (rankingMap.getRanking(sbn.key, ranking)) {
                    rankByKey[sbn.key] = ranking.rank
                }
            }
        }

        val intents = HashMap<String, PendingIntent>(active.size)
        val items = active.mapNotNull { sbn ->
            if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
                return@mapNotNull null
            }
            val extras = sbn.notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            if (title.isBlank() && text.isBlank()) return@mapNotNull null

            sbn.notification.contentIntent?.let { intents[sbn.key] = it }
            NotificationItem(
                key = sbn.key,
                packageName = sbn.packageName,
                appLabel = resolveAppLabel(sbn.packageName),
                title = title,
                text = text,
                postTime = sbn.postTime,
                isClearable = sbn.isClearable
            )
        }

        val groups = NotificationRankingEngine.rankAndGroup(items, rankByKey)
        NotificationStore.updateSnapshot(groups, intents)
    }

    private fun resolveAppLabel(packageName: String): String = runCatching {
        val appInfo = packageManager.getApplicationInfo(packageName, 0)
        packageManager.getApplicationLabel(appInfo).toString()
    }.getOrDefault(packageName)
}
