package com.example.multiplayer.transport

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.core.engine.MatchMode
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

/**
 * Android 12–16 compliant runtime permission and radio state helper
 * for Nearby Connections (Same Wi-Fi and Bluetooth). Never requests media/storage permissions.
 */
object NearbyPermissionHelper {

    fun requiredPermissions(mode: MatchMode): List<String> {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_SCAN
            perms += Manifest.permission.BLUETOOTH_ADVERTISE
            perms += Manifest.permission.BLUETOOTH_CONNECT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && mode == MatchMode.SAME_WIFI) {
            perms += Manifest.permission.NEARBY_WIFI_DEVICES
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S) {
            perms += Manifest.permission.ACCESS_FINE_LOCATION
        }
        return perms.distinct()
    }

    fun missingPermissions(context: Context, mode: MatchMode): List<String> {
        return requiredPermissions(mode).filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasAllPermissions(context: Context, mode: MatchMode): Boolean {
        return missingPermissions(context, mode).isEmpty()
    }

    fun isPlayServicesAvailable(context: Context): Boolean = try {
        GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    } catch (_: Throwable) {
        false
    }

    fun isBluetoothEnabled(context: Context): Boolean = try {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        manager?.adapter?.isEnabled == true
    } catch (_: SecurityException) {
        true
    } catch (_: Throwable) {
        false
    }

    fun isWifiEnabled(context: Context): Boolean = try {
        val manager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        manager?.isWifiEnabled == true
    } catch (_: Throwable) {
        false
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

    fun openWifiSettingsIntent(): Intent {
        return Intent(Settings.ACTION_WIFI_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
