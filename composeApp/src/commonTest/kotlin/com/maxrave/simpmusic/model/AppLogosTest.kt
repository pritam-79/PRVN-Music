package com.maxrave.simpmusic.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppLogosTest {
    @Test
    fun `collection contains exactly 17 unique designs with Minimal Neon default and one Liquid Glass Special`() {
        assertEquals(17, AppLogos.ALL.size)
        assertEquals(
            (1..17).map { "prvn_logo_${it.toString().padStart(2, '0')}" },
            AppLogos.ALL.map { it.id },
        )
        assertEquals(17, AppLogos.ALL.map { it.name }.toSet().size)

        val defaults = AppLogos.ALL.filter { it.isDefault }
        assertEquals(1, defaults.size)
        assertEquals("prvn_logo_01", defaults.first().id)
        assertEquals("V1 — Minimal Neon", defaults.first().name)

        val specials = AppLogos.ALL.filter { it.isSpecial }
        assertEquals(1, specials.size)
        assertTrue(specials.first().name.contains("Liquid Glass", ignoreCase = true))
        assertEquals(1, AppLogos.ALL.count { it.name.contains("Liquid Glass", ignoreCase = true) })
    }

    @Test
    fun `legacy logo ids migrate cleanly to 17-logo collection`() {
        assertEquals("prvn_logo_01", AppLogos.migrateId("prvn_logo_13_v14"))
        assertEquals("prvn_logo_01", AppLogos.migrateId("prvn_logo_13", fromVersion = null))
        assertEquals("prvn_logo_06", AppLogos.migrateId("prvn_logo_16", fromVersion = "2"))
        assertEquals("prvn_logo_16", AppLogos.migrateId("prvn_logo_17", fromVersion = "2"))
        assertEquals("prvn_logo_17", AppLogos.migrateId("prvn_logo_18", fromVersion = "2"))
        assertEquals("prvn_logo_16", AppLogos.migrateId("prvn_logo_16", fromVersion = "3"))
        assertEquals("prvn_logo_17", AppLogos.migrateId("prvn_logo_18", fromVersion = "3"))
        assertEquals("prvn_logo_01", AppLogos.migrateId("unknown_logo", fromVersion = "3"))
    }
}
