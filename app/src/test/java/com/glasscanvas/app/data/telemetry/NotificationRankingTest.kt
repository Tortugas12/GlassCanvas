package com.glasscanvas.app.data.telemetry

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationRankingTest {

    @Test
    fun rankAndGroup_ordersStrictlyByRankingMapPriorityAndGroupsByPackage() {
        val items = listOf(
            NotificationItem(
                key = "k-mail-low",
                packageName = "com.mail",
                appLabel = "Mail",
                title = "Newsletter",
                text = "Weekly digest",
                postTime = 5000L,
                isClearable = true
            ),
            NotificationItem(
                key = "k-chat-top",
                packageName = "com.chat",
                appLabel = "Chat",
                title = "Alex",
                text = "Are you free?",
                postTime = 2000L,
                isClearable = true
            ),
            NotificationItem(
                key = "k-mail-urgent",
                packageName = "com.mail",
                appLabel = "Mail",
                title = "Security Alert",
                text = "New sign-in",
                postTime = 1000L,
                isClearable = true
            ),
            NotificationItem(
                key = "k-chat-second",
                packageName = "com.chat",
                appLabel = "Chat",
                title = "Sam",
                text = "Lunch?",
                postTime = 4000L,
                isClearable = true
            )
        )

        // RankingMap places k-mail-urgent (#0), then k-chat-top (#1), then k-chat-second (#2), then k-mail-low (#5)
        val rankMap = mapOf(
            "k-mail-urgent" to 0,
            "k-chat-top" to 1,
            "k-chat-second" to 2,
            "k-mail-low" to 5
        )

        val groups = NotificationRankingEngine.rankAndGroup(items, rankMap)

        assertEquals(2, groups.size)
        // Mail group comes first because its top item has rank 0
        assertEquals("com.mail", groups[0].packageName)
        assertEquals(0, groups[0].topRank)
        assertEquals(listOf("k-mail-urgent", "k-mail-low"), groups[0].items.map { it.key })

        // Chat group comes second with rank 1
        assertEquals("com.chat", groups[1].packageName)
        assertEquals(1, groups[1].topRank)
        assertEquals(listOf("k-chat-top", "k-chat-second"), groups[1].items.map { it.key })
    }

    @Test
    fun rankAndGroup_placesUnrankedItemsAfterRankedOrderedByNewestPostTime() {
        val items = listOf(
            NotificationItem("k-unranked-old", "com.a", "App A", "Old", "Msg", 1000L, true),
            NotificationItem("k-unranked-new", "com.b", "App B", "New", "Msg", 9000L, true),
            NotificationItem("k-ranked", "com.c", "App C", "Ranked", "Msg", 500L, true)
        )

        val groups = NotificationRankingEngine.rankAndGroup(items, mapOf("k-ranked" to 3))

        assertEquals(listOf("com.c", "com.b", "com.a"), groups.map { it.packageName })
        assertEquals(3, groups[0].topRank)
        assertEquals(Int.MAX_VALUE, groups[1].topRank)
    }
}
