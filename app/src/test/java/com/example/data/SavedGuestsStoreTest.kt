package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedGuestsStoreTest {

    @Test
    fun addName_excludesComputerAndDeduplicatesCaseInsensitively() {
        var list = emptyList<String>()
        list = SavedGuestsStore.addName(list, "Computer")
        list = SavedGuestsStore.addName(list, "Computer 2")
        list = SavedGuestsStore.addName(list, "AI")
        assertTrue(list.isEmpty())

        list = SavedGuestsStore.addName(list, "Rafi")
        list = SavedGuestsStore.addName(list, "Nabila")
        list = SavedGuestsStore.addName(list, "rafi")
        assertEquals(listOf("rafi", "Nabila"), list)
    }

    @Test
    fun addName_capsAtTwelveAndRemoveDeletesEntry() {
        var list = emptyList<String>()
        for (i in 1..16) {
            list = SavedGuestsStore.addName(list, "Guest$i")
        }
        assertEquals(SavedGuestsStore.MAX_GUESTS, list.size)
        assertEquals("Guest16", list.first())

        val afterRemove = SavedGuestsStore.removeName(list, "guest16")
        assertEquals(11, afterRemove.size)
        assertFalse(afterRemove.contains("Guest16"))
    }
}
