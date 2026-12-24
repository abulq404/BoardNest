package com.example.multiplayer.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothDeviceFilterTest {

    @Test
    fun allowsPhoneAndComputerTabletClassesOnly() {
        assertTrue(BluetoothDeviceFilter.isPhoneCandidate(BluetoothDeviceFilter.MAJOR_PHONE))
        assertTrue(BluetoothDeviceFilter.isPhoneCandidate(BluetoothDeviceFilter.MAJOR_COMPUTER))
    }

    @Test
    fun filtersOutSpeakersWatchesAndOtherAccessories() {
        assertFalse(BluetoothDeviceFilter.isPhoneCandidate(BluetoothDeviceFilter.MAJOR_AUDIO_VIDEO))
        assertFalse(BluetoothDeviceFilter.isPhoneCandidate(BluetoothDeviceFilter.MAJOR_WEARABLE))
        assertFalse(BluetoothDeviceFilter.isPhoneCandidate(BluetoothDeviceFilter.MAJOR_PERIPHERAL))
        assertFalse(BluetoothDeviceFilter.isPhoneCandidate(BluetoothDeviceFilter.MAJOR_HEALTH))
        assertFalse(BluetoothDeviceFilter.isPhoneCandidate(BluetoothDeviceFilter.MAJOR_TOY))
        assertFalse(BluetoothDeviceFilter.isPhoneCandidate(BluetoothDeviceFilter.MAJOR_IMAGING))
        assertFalse(BluetoothDeviceFilter.isPhoneCandidate(BluetoothDeviceFilter.MAJOR_UNCATEGORIZED))
        assertFalse(BluetoothDeviceFilter.isPhoneCandidate(null))
    }

    @Test
    fun partitionDevicesSeparatesPhonesFromEwaSpeakerAndHryFineWatch() {
        val all = listOf(
            PairedBluetoothDeviceInfo("EWA Audio A103", "AA:BB:CC:00:00:01", BluetoothDeviceFilter.MAJOR_AUDIO_VIDEO),
            PairedBluetoothDeviceInfo("HryFine", "AA:BB:CC:00:00:02", BluetoothDeviceFilter.MAJOR_WEARABLE),
            PairedBluetoothDeviceInfo("Galaxy A54", "AA:BB:CC:00:00:03", BluetoothDeviceFilter.MAJOR_PHONE),
            PairedBluetoothDeviceInfo("Redmi Note", "AA:BB:CC:00:00:04", BluetoothDeviceFilter.MAJOR_PHONE),
            PairedBluetoothDeviceInfo("Mi Band", "AA:BB:CC:00:00:05", BluetoothDeviceFilter.MAJOR_HEALTH),
            PairedBluetoothDeviceInfo("BT Keyboard", "AA:BB:CC:00:00:06", BluetoothDeviceFilter.MAJOR_PERIPHERAL),
        )
        val (phones, others) = BluetoothDeviceFilter.partitionDevices(all)
        assertEquals(listOf("Galaxy A54", "Redmi Note"), phones.map { it.name })
        assertEquals(4, others.size)
        assertTrue(others.any { it.name == "EWA Audio A103" })
        assertTrue(others.any { it.name == "HryFine" })
    }
}
