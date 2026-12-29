package com.example.multiplayer.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.core.engine.MatchMode

data class PairedBluetoothDeviceInfo(
    val name: String,
    val address: String,
    val majorDeviceClass: Int? = null,
    val isDiscoveredUnpaired: Boolean = false
)

/**
 * Android 12–16 compliant runtime permission and Bluetooth radio helper.
 * Location is requested strictly on Android 11 (API 30) and below.
 */
object NearbyPermissionHelper {

    fun requiredPermissions(mode: MatchMode = MatchMode.BLUETOOTH): List<String> {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_SCAN
            perms += Manifest.permission.BLUETOOTH_ADVERTISE
            perms += Manifest.permission.BLUETOOTH_CONNECT
        } else {
            perms += Manifest.permission.ACCESS_FINE_LOCATION
        }
        return perms.distinct()
    }

    fun requiresLocationForScan(): Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.R

    fun hasClassicBluetoothPermissions(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(context, Manifest.permission.BLUETOOTH_CONNECT) &&
                hasPermission(context, Manifest.permission.BLUETOOTH_SCAN) &&
                hasPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE)
        } else {
            hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun missingPermissions(
        context: Context,
        mode: MatchMode = MatchMode.BLUETOOTH
    ): List<String> {
        return requiredPermissions(mode).filter { perm -> !hasPermission(context, perm) }
    }

    fun hasAllPermissions(context: Context, mode: MatchMode = MatchMode.BLUETOOTH): Boolean {
        return missingPermissions(context, mode).isEmpty()
    }

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            true
        }
    }

    fun hasBluetoothScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(context, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun isBluetoothEnabled(context: Context): Boolean = try {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        manager?.adapter?.isEnabled == true
    } catch (_: SecurityException) {
        true
    } catch (_: Throwable) {
        false
    }

    fun isLocationEnabled(context: Context): Boolean = try {
        if (!requiresLocationForScan()) return true
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            val mode = Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.LOCATION_MODE,
                Settings.Secure.LOCATION_MODE_OFF
            )
            mode != Settings.Secure.LOCATION_MODE_OFF
        }
    } catch (_: Throwable) {
        true
    }

    @SuppressLint("MissingPermission")
    fun getBondedBluetoothDevices(context: Context): List<PairedBluetoothDeviceInfo> {
        if (!hasBluetoothConnectPermission(context)) return emptyList()
        return try {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val bonded = manager?.adapter?.bondedDevices ?: return emptyList()
            bonded.mapNotNull { dev ->
                val addr = dev.address ?: return@mapNotNull null
                val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth device"
                val major = runCatching { dev.bluetoothClass?.majorDeviceClass }.getOrNull()
                PairedBluetoothDeviceInfo(
                    name = name,
                    address = addr,
                    majorDeviceClass = major,
                    isDiscoveredUnpaired = false
                )
            }.sortedWith(
                compareByDescending<PairedBluetoothDeviceInfo> {
                    BluetoothDeviceFilter.isPhoneCandidate(it.majorDeviceClass)
                }.thenBy { it.name.lowercase() }
            )
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun requestDiscoverableIntent(durationSeconds: Int = 120): Intent {
        return Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, durationSeconds.coerceIn(1, 300))
        }
    }

    fun openAppSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openBluetoothSettingsIntent(): Intent {
        return Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun requestEnableBluetoothIntent(): Intent {
        return Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
    }

    fun openLocationSettingsIntent(): Intent {
        return Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
