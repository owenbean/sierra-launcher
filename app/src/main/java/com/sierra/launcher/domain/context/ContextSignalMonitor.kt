package com.sierra.launcher.domain.context

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

class ContextSignalMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager = appContext.getSystemService(ConnectivityManager::class.java)
    private val wifiManager = appContext.getSystemService(WifiManager::class.java)
    private val bluetoothManager = appContext.getSystemService(BluetoothManager::class.java)
    private val locationManager = appContext.getSystemService(LocationManager::class.java)

    private val activeAclDevices = ConcurrentHashMap<String, BtDeviceIdentifier>()
    private var a2dpProxy: BluetoothProfile? = null
    private var headsetProxy: BluetoothProfile? = null

    private var isMonitoring = false

    private val _snapshotFlow = MutableStateFlow(buildImmediateSnapshot(wifiSsidOverride = null))
    val snapshotFlow: StateFlow<ContextSnapshot> = _snapshotFlow.asStateFlow()

    private val wifiNetworkCallback = object : ConnectivityManager.NetworkCallback(
        FLAG_INCLUDE_LOCATION_INFO
    ) {
        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            if (networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                val wifiInfo = networkCapabilities.transportInfo as? WifiInfo
                val ssid = normalizeSsid(wifiInfo?.ssid) ?: queryFallbackWifiSsid()
                _snapshotFlow.update { current ->
                    current.copy(
                        connectedWifiSsid = ssid,
                        currentTime = LocalDateTime.now(),
                        hasFineLocationPermission = hasFineLocation(),
                        isLocationEnabled = isSystemLocationEnabled()
                    )
                }
            }
        }

        override fun onLost(network: Network) {
            val stillOnWifi = queryFallbackWifiSsid()
            _snapshotFlow.update { current ->
                current.copy(
                    connectedWifiSsid = stillOnWifi,
                    currentTime = LocalDateTime.now()
                )
            }
        }
    }

    private val systemBroadcastReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                Intent.ACTION_TIME_TICK,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_DATE_CHANGED -> {
                    _snapshotFlow.update { it.copy(currentTime = LocalDateTime.now()) }
                }

                Intent.ACTION_BATTERY_CHANGED -> {
                    val (pct, charging) = parseBatteryIntent(intent)
                    _snapshotFlow.update {
                        it.copy(
                            batteryPercent = pct,
                            chargingState = charging,
                            currentTime = LocalDateTime.now()
                        )
                    }
                }

                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    if (hasBluetoothConnect()) {
                        val device = IntentCompat.getParcelableExtra(
                            intent,
                            BluetoothDevice.EXTRA_DEVICE,
                            BluetoothDevice::class.java
                        )
                        if (device != null) {
                            val name = runCatching { device.name }.getOrNull().orEmpty()
                            val addr = runCatching { device.address }.getOrNull()
                            val key = addr ?: name
                            if (key.isNotBlank()) {
                                activeAclDevices[key] = BtDeviceIdentifier(addr, name.ifBlank { key })
                            }
                        }
                        refreshConnectedBluetooth()
                    }
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (hasBluetoothConnect()) {
                        val device = IntentCompat.getParcelableExtra(
                            intent,
                            BluetoothDevice.EXTRA_DEVICE,
                            BluetoothDevice::class.java
                        )
                        if (device != null) {
                            val addr = runCatching { device.address }.getOrNull()
                            val name = runCatching { device.name }.getOrNull().orEmpty()
                            val key = addr ?: name
                            activeAclDevices.remove(key)
                        }
                        refreshConnectedBluetooth()
                    }
                }

                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_OFF) {
                        activeAclDevices.clear()
                    }
                    refreshConnectedBluetooth()
                }

                LocationManager.MODE_CHANGED_ACTION,
                WifiManager.NETWORK_STATE_CHANGED_ACTION -> {
                    refreshNow()
                }
            }
        }
    }

    private val btProfileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dpProxy = proxy
                BluetoothProfile.HEADSET -> headsetProxy = proxy
            }
            refreshConnectedBluetooth()
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dpProxy = null
                BluetoothProfile.HEADSET -> headsetProxy = null
            }
            refreshConnectedBluetooth()
        }
    }

    fun startMonitoring() {
        if (isMonitoring) {
            refreshNow()
            return
        }
        isMonitoring = true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(
            appContext,
            systemBroadcastReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )

        val wifiRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching {
            connectivityManager?.registerNetworkCallback(wifiRequest, wifiNetworkCallback)
        }

        bindBluetoothProfilesIfPermitted()
        refreshNow()
    }

    fun stopMonitoring() {
        if (!isMonitoring) return
        isMonitoring = false

        runCatching { appContext.unregisterReceiver(systemBroadcastReceiver) }
        runCatching { connectivityManager?.unregisterNetworkCallback(wifiNetworkCallback) }

        val adapter = bluetoothManager?.adapter
        if (adapter != null) {
            a2dpProxy?.let { runCatching { adapter.closeProfileProxy(BluetoothProfile.A2DP, it) } }
            headsetProxy?.let { runCatching { adapter.closeProfileProxy(BluetoothProfile.HEADSET, it) } }
        }
        a2dpProxy = null
        headsetProxy = null
    }

    fun refreshNow() {
        bindBluetoothProfilesIfPermitted()
        _snapshotFlow.value = buildImmediateSnapshot(wifiSsidOverride = null)
    }

    @SuppressLint("MissingPermission")
    fun getBondedBluetoothDevices(): List<BtDeviceIdentifier> {
        if (!hasBluetoothConnect()) return emptyList()
        val bonded = runCatching { bluetoothManager?.adapter?.bondedDevices }.getOrNull().orEmpty()
        return bonded.mapNotNull { device ->
            val addr = runCatching { device.address }.getOrNull()
            val name = runCatching { device.name }.getOrNull()?.trim().orEmpty()
            if (addr == null && name.isEmpty()) {
                null
            } else {
                BtDeviceIdentifier(address = addr, name = name.ifEmpty { addr.orEmpty() })
            }
        }.sortedBy { it.name.lowercase() }
    }

    private fun bindBluetoothProfilesIfPermitted() {
        if (!hasBluetoothConnect()) return
        val adapter = bluetoothManager?.adapter ?: return
        if (a2dpProxy == null) {
            runCatching { adapter.getProfileProxy(appContext, btProfileListener, BluetoothProfile.A2DP) }
        }
        if (headsetProxy == null) {
            runCatching { adapter.getProfileProxy(appContext, btProfileListener, BluetoothProfile.HEADSET) }
        }
    }

    private fun refreshConnectedBluetooth() {
        _snapshotFlow.update {
            it.copy(
                connectedBluetoothDevices = queryConnectedBluetoothDevices(),
                hasBluetoothConnectPermission = hasBluetoothConnect(),
                currentTime = LocalDateTime.now()
            )
        }
    }

    private fun buildImmediateSnapshot(wifiSsidOverride: String?): ContextSnapshot {
        val stickyBattery = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val (pct, charging) = parseBatteryIntent(stickyBattery)

        return ContextSnapshot(
            connectedWifiSsid = wifiSsidOverride ?: queryFallbackWifiSsid(),
            currentTime = LocalDateTime.now(),
            connectedBluetoothDevices = queryConnectedBluetoothDevices(),
            batteryPercent = pct,
            chargingState = charging,
            hasFineLocationPermission = hasFineLocation(),
            hasCoarseLocationPermission = hasCoarseLocation(),
            isLocationEnabled = isSystemLocationEnabled(),
            hasBluetoothConnectPermission = hasBluetoothConnect()
        )
    }

    @Suppress("DEPRECATION")
    private fun queryFallbackWifiSsid(): String? {
        val cm = connectivityManager ?: return null
        val activeNetwork = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null

        val fromCaps = normalizeSsid((caps.transportInfo as? WifiInfo)?.ssid)
        if (fromCaps != null) return fromCaps

        if (!hasFineLocation() || !isSystemLocationEnabled()) return null
        val legacyInfo = runCatching { wifiManager?.connectionInfo }.getOrNull()
        return normalizeSsid(legacyInfo?.ssid)
    }

    @SuppressLint("MissingPermission")
    private fun queryConnectedBluetoothDevices(): Set<BtDeviceIdentifier> {
        if (!hasBluetoothConnect()) return emptySet()
        val collected = LinkedHashMap<String, BtDeviceIdentifier>()

        activeAclDevices.forEach { (k, v) -> collected[k] = v }

        val profileDevices = mutableListOf<BluetoothDevice>()
        runCatching { a2dpProxy?.connectedDevices?.let(profileDevices::addAll) }
        runCatching { headsetProxy?.connectedDevices?.let(profileDevices::addAll) }
        runCatching {
            bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT)?.let(profileDevices::addAll)
        }

        // Also check bonded devices via hidden isConnected method if available on OEM builds
        val bonded = runCatching { bluetoothManager?.adapter?.bondedDevices }.getOrNull().orEmpty()
        for (device in bonded) {
            val connected = runCatching {
                val method = device.javaClass.getMethod("isConnected")
                method.invoke(device) as? Boolean ?: false
            }.getOrDefault(false)
            if (connected) {
                profileDevices.add(device)
            }
        }

        for (device in profileDevices) {
            val addr = runCatching { device.address }.getOrNull()
            val name = runCatching { device.name }.getOrNull()?.trim().orEmpty()
            val key = addr ?: name
            if (key.isNotBlank()) {
                collected[key] = BtDeviceIdentifier(addr, name.ifEmpty { key })
            }
        }

        return collected.values.toSet()
    }

    private fun parseBatteryIntent(intent: Intent?): Pair<Int, ActiveChargingState> {
        if (intent == null) return 100 to ActiveChargingState.DISCHARGING
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            100
        }
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val charging = when {
            (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> ActiveChargingState.WIRELESS
            (plugged and (BatteryManager.BATTERY_PLUGGED_AC or BatteryManager.BATTERY_PLUGGED_USB or BatteryManager.BATTERY_PLUGGED_DOCK)) != 0 ->
                ActiveChargingState.AC_USB
            else -> ActiveChargingState.DISCHARGING
        }
        return percent to charging
    }

    fun hasFineLocation(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCoarseLocation(): Boolean {
        return hasFineLocation() || ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasBluetoothConnect(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isSystemLocationEnabled(): Boolean {
        return runCatching { locationManager?.isLocationEnabled ?: false }.getOrDefault(false)
    }

    companion object {
        fun normalizeSsid(rawSsid: String?): String? {
            if (rawSsid.isNullOrBlank()) return null
            val unquoted = rawSsid.trim().removeSurrounding("\"")
            if (unquoted.isBlank()) return null
            if (unquoted.equals("<unknown ssid>", ignoreCase = true)) return null
            if (unquoted == "0x") return null
            return unquoted
        }
    }
}
