package com.example.geowatchbridge.watch

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DiscoveredCharacteristic(
    val uuid: String,
    val propertiesLabel: String
)

data class DiscoveredGattService(
    val uuid: String,
    val isKnownXiaomi: Boolean,
    val characteristics: List<DiscoveredCharacteristic>
)

enum class BleConnectionStatus(val labelKa: String) {
    DISCONNECTED("გათიშულია"),
    CONNECTING("უკავშირდება..."),
    DISCOVERING("სერვისების ძიება..."),
    CONNECTED("დაკავშირებულია"),
    ERROR("შეცდომა")
}

data class BondedDeviceItem(
    val name: String,
    val address: String
)

data class WatchBleState(
    val status: BleConnectionStatus = BleConnectionStatus.DISCONNECTED,
    val hasBluetoothPermission: Boolean = false,
    val targetMac: String? = null,
    val isSystemBonded: Boolean = false,
    val bondedName: String? = null,
    val classicUuids: List<String> = emptyList(),
    val bondedDevices: List<BondedDeviceItem> = emptyList(),
    val mtu: Int? = null,
    val services: List<DiscoveredGattService> = emptyList(),
    val errorMessage: String? = null,
    val logs: List<String> = emptyList()
)

class WatchBleClient(private val context: Context) {

    private val _state = MutableStateFlow(WatchBleState())
    val state: StateFlow<WatchBleState> = _state.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    /**
     * Checks system Bluetooth bond state and SDP UUIDs (BR/EDR & DUAL) without opening a new GATT connection.
     */
    @SuppressLint("MissingPermission")
    fun refreshSystemBondInfo(macAddress: String?, hasPermission: Boolean = true) {
        val normalizedMac = macAddress?.trim()?.uppercase(Locale.US)
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter ?: run {
            _state.value = _state.value.copy(hasBluetoothPermission = hasPermission, targetMac = normalizedMac)
            return
        }

        val bondedList = if (hasPermission) {
            runCatching {
                adapter.bondedDevices?.map { BondedDeviceItem(it.name ?: "Unknown", it.address) }.orEmpty()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val bonded = if (hasPermission && !normalizedMac.isNullOrBlank()) {
            runCatching {
                adapter.bondedDevices?.firstOrNull { it.address.equals(normalizedMac, ignoreCase = true) }
            }.getOrNull()
        } else {
            null
        }

        val uuids = if (hasPermission && bonded != null) {
            runCatching {
                bonded.uuids?.map { it.uuid.toString().lowercase(Locale.US) }.orEmpty()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val bondedName = bonded?.name ?: bondedList.firstOrNull { it.address.equals(normalizedMac, ignoreCase = true) }?.name

        _state.value = _state.value.copy(
            hasBluetoothPermission = hasPermission,
            targetMac = normalizedMac,
            isSystemBonded = bonded != null,
            bondedName = bondedName,
            classicUuids = uuids,
            bondedDevices = bondedList
        )
    }

    @SuppressLint("MissingPermission")
    fun connect(macAddress: String) {
        val normalizedMac = macAddress.trim().uppercase(Locale.US)
        if (!BluetoothAdapter.checkBluetoothAddress(normalizedMac)) {
            _state.value = _state.value.copy(
                status = BleConnectionStatus.ERROR,
                targetMac = normalizedMac,
                errorMessage = "არასწორი MAC მისამართი: $normalizedMac",
                logs = appendLog("არასწორი MAC: $normalizedMac")
            )
            return
        }

        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _state.value = _state.value.copy(
                status = BleConnectionStatus.ERROR,
                targetMac = normalizedMac,
                errorMessage = "Bluetooth გამორთულია ან მიუწვდომელია",
                logs = appendLog("Bluetooth გამორთულია")
            )
            return
        }

        disconnect()
        refreshSystemBondInfo(normalizedMac)
        _state.value = _state.value.copy(
            status = BleConnectionStatus.CONNECTING,
            targetMac = normalizedMac,
            errorMessage = null,
            logs = appendLog("GATT დაკავშირება (TRANSPORT_AUTO) $normalizedMac-ზე...")
        )

        val device = runCatching { adapter.getRemoteDevice(normalizedMac) }.getOrNull()
        if (device == null) {
            appendAndSet(BleConnectionStatus.ERROR, "მოწყობილობა ვერ მოიძებნა", error = "მოწყობილობა ვერ მოიძებნა")
            return
        }

        gatt = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                @Suppress("DEPRECATION")
                device.connectGatt(context.applicationContext, false, callback, BluetoothDevice.TRANSPORT_AUTO)
            } else {
                @Suppress("DEPRECATION")
                device.connectGatt(context.applicationContext, false, callback)
            }
        }.onFailure { err ->
            appendAndSet(BleConnectionStatus.ERROR, "connectGatt შეცდომა: ${err.message}", error = err.message)
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        runCatching {
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
        _state.value = _state.value.copy(
            status = BleConnectionStatus.DISCONNECTED,
            errorMessage = null,
            logs = appendLog("GATT არხი გაითიშა")
        )
    }

    private val callback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                runCatching { gatt.close() }
                this@WatchBleClient.gatt = null
                val hint = when (status) {
                    133 -> " (Status 133: ძირითადი მიზეზი — Mi Fitness აპი იკავებს კავშირს. დახურეთ Mi Fitness ფონური რეჟიმიდან!)"
                    8 -> " (Status 8: ტაიმაუტი — საათი შორსაა ან არ პასუხობს)"
                    else -> ""
                }
                appendAndSet(
                    BleConnectionStatus.ERROR,
                    "GATT შეცდომა (status=$status)$hint",
                    error = "GATT სტატუსი: $status$hint"
                )
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _state.value = _state.value.copy(
                        status = BleConnectionStatus.DISCOVERING,
                        errorMessage = null,
                        logs = appendLog("დაკავშირებულია! ვითხოვ MTU-ს და სერვისებს...")
                    )
                    runCatching { gatt.requestMtu(512) }
                    runCatching { gatt.discoverServices() }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    _state.value = _state.value.copy(
                        status = BleConnectionStatus.DISCONNECTED,
                        logs = appendLog("საათი გაითიშა")
                    )
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            _state.value = _state.value.copy(
                mtu = if (status == BluetoothGatt.GATT_SUCCESS) mtu else _state.value.mtu,
                logs = appendLog("MTU: $mtu (status=$status)")
            )
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                appendAndSet(
                    BleConnectionStatus.ERROR,
                    "სერვისების ძიების შეცდომა (status=$status)",
                    error = "onServicesDiscovered: $status"
                )
                return
            }

            val mapped = gatt.services.map { service ->
                val svcUuid = service.uuid.toString().lowercase(Locale.US)
                DiscoveredGattService(
                    uuid = svcUuid,
                    isKnownXiaomi = isKnownXiaomiService(svcUuid),
                    characteristics = service.characteristics.map { ch ->
                        DiscoveredCharacteristic(
                            uuid = ch.uuid.toString().lowercase(Locale.US),
                            propertiesLabel = describeProperties(ch.properties)
                        )
                    }
                )
            }

            val xiaomiCount = mapped.count { it.isKnownXiaomi }
            _state.value = _state.value.copy(
                status = BleConnectionStatus.CONNECTED,
                services = mapped,
                errorMessage = null,
                logs = appendLog("ნაპოვნია ${mapped.size} სერვისი (Xiaomi: $xiaomiCount)")
            )
        }
    }

    private fun isKnownXiaomiService(uuid: String): Boolean {
        return uuid.startsWith("0000fe95-") ||
            uuid.startsWith("0000fdab-") ||
            uuid.startsWith("0000fee0-") ||
            uuid.startsWith("0000fee1-") ||
            uuid.startsWith("0000ff10-") ||
            uuid.contains("00001800-") ||
            uuid.contains("0000180a-")
    }

    private fun describeProperties(props: Int): String = buildList {
        if ((props and BluetoothGattCharacteristic.PROPERTY_READ) != 0) add("R")
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) add("W")
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) add("WNR")
        if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) add("N")
        if ((props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) add("I")
    }.joinToString("/")

    private fun appendAndSet(status: BleConnectionStatus, msg: String, error: String? = null) {
        _state.value = _state.value.copy(
            status = status,
            errorMessage = error,
            logs = appendLog(msg)
        )
    }

    private fun appendLog(msg: String): List<String> {
        return (_state.value.logs + logLine(msg)).takeLast(40)
    }

    private fun logLine(msg: String): String = "[${timeFormat.format(Date())}] $msg"
}
