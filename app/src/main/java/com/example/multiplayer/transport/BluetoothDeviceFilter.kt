package com.example.multiplayer.transport

/**
 * Pure-JVM Bluetooth device class filter so Paired/Nearby device lists show phones
 * (and Android tablets/handhelds) by default while excluding speakers, watches,
 * audio gear, health devices, toys, and peripherals.
 */
object BluetoothDeviceFilter {
    // Mirrors android.bluetooth.BluetoothClass.Device.Major constants so this stays pure-JVM testable.
    const val MAJOR_MISC = 0x0000
    const val MAJOR_COMPUTER = 0x0100
    const val MAJOR_PHONE = 0x0200
    const val MAJOR_NETWORKING = 0x0300
    const val MAJOR_AUDIO_VIDEO = 0x0400
    const val MAJOR_PERIPHERAL = 0x0500
    const val MAJOR_IMAGING = 0x0600
    const val MAJOR_WEARABLE = 0x0700
    const val MAJOR_TOY = 0x0800
    const val MAJOR_HEALTH = 0x0900
    const val MAJOR_UNCATEGORIZED = 0x1F00

    /**
     * Returns true for PHONE (always) and COMPUTER (tablets/handhelds).
     * Excludes AUDIO_VIDEO (speakers/earbuds), WEARABLE (watches), PERIPHERAL,
     * HEALTH, TOY, IMAGING, NETWORKING, MISC, and UNCATEGORIZED/null.
     */
    fun isPhoneCandidate(majorDeviceClass: Int?): Boolean {
        return majorDeviceClass == MAJOR_PHONE || majorDeviceClass == MAJOR_COMPUTER
    }

    /**
     * Splits devices into (phoneCandidates, otherAccessories).
     */
    fun partitionDevices(devices: List<PairedBluetoothDeviceInfo>): Pair<List<PairedBluetoothDeviceInfo>, List<PairedBluetoothDeviceInfo>> {
        val phones = mutableListOf<PairedBluetoothDeviceInfo>()
        val others = mutableListOf<PairedBluetoothDeviceInfo>()
        for (device in devices) {
            if (isPhoneCandidate(device.majorDeviceClass)) {
                phones += device
            } else {
                others += device
            }
        }
        return phones to others
    }
}
