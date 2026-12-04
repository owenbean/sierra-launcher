package com.sierra.launcher.domain.context

import java.time.LocalDateTime

enum class ActiveChargingState {
    DISCHARGING,
    AC_USB,
    WIRELESS;

    val isCharging: Boolean
        get() = this == AC_USB || this == WIRELESS
}

data class BtDeviceIdentifier(
    val address: String?,
    val name: String
)

data class ContextSnapshot(
    val connectedWifiSsid: String? = null,
    val currentTime: LocalDateTime = LocalDateTime.now(),
    val connectedBluetoothDevices: Set<BtDeviceIdentifier> = emptySet(),
    val batteryPercent: Int = 100,
    val chargingState: ActiveChargingState = ActiveChargingState.DISCHARGING,
    val hasFineLocationPermission: Boolean = false,
    val hasCoarseLocationPermission: Boolean = false,
    val isLocationEnabled: Boolean = false,
    val hasBluetoothConnectPermission: Boolean = false
)
