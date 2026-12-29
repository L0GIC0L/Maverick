package com.l0gic0l.maverick.gimbal

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.akshatnerella.osmo.Orientation
import com.akshatnerella.osmo.OsmoMobile
import com.l0gic0l.maverick.data.Journal
import com.l0gic0l.maverick.data.Prefs
import com.l0gic0l.maverick.film.Way
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The Osmo Mobile: finds it, holds the connection, and turns it the way the app means. For the main thread. */
@SuppressLint("MissingPermission")
class Gimbal(private val context: Context, private val prefs: Prefs, private val scope: CoroutineScope) : Head {
    private val all = MutableStateFlow(GimbalState())
    val state: StateFlow<GimbalState> = all.asStateFlow()
    override val now get() = all.value

    /** The lens on the side of the screen is in use. For it, up is the other way round. */
    var front = false

    private var osmo: OsmoMobile? = null
    private var search: Job? = null
    private var scan: ScanCallback? = null
    private val radio get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun allowed() = PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /** Connects to the gimbal of last time as soon as it is around. */
    fun wake() { val address = prefs.now.gimbal; if (osmo == null && search == null && address != null && allowed() && radio?.isEnabled == true) open(address, prefs.now.gimbalName) }

    /** Looks for a gimbal and takes the first one that answers. */
    fun find() {
        close()
        if (!allowed()) return say("Maverick may not use Bluetooth")
        if (radio?.isEnabled != true) return say("Bluetooth is off")
        val scanner = radio?.bluetoothLeScanner ?: return say("Bluetooth is off")
        all.value = GimbalState(Link.SEARCHING)
        val found = object : ScanCallback() {
            override fun onScanResult(type: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: result.device.name ?: return
                if (scan !== this || !isGimbal(name)) return
                halt()
                Journal.note("Gimbal", "Found $name")
                prefs.change { copy(gimbal = result.device.address, gimbalName = name) }
                open(result.device.address, name)
            }
            override fun onScanFailed(error: Int) { if (scan === this) { halt(); say("Android could not search (error $error). Turn Bluetooth off and on again.") } }
        }
        scan = found
        scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), found)
        search = scope.launch { delay(20_000); search = null; halt(); say("No gimbal found. Switch it on, and close DJI Mimo on every phone: only one app can hold it.") }
    }

    private fun halt() {
        search?.cancel(); search = null
        scan?.let { s -> runCatching { radio?.bluetoothLeScanner?.stopScan(s) } }
        scan = null
    }

    private fun open(address: String, name: String?) {
        all.value = GimbalState(Link.CONNECTING, name)
        osmo = OsmoMobile(context, address) { o ->
            if (o !== osmo) return@OsmoMobile
            val a = o.attitude
            if ((a != null) != (now.link == Link.READY)) Journal.note("Gimbal", if (a != null) "Connected" else "Connection gone")
            all.update { it.copy(link = if (a != null) Link.READY else Link.CONNECTING, pan = a?.pan, tilt = a?.tilt, landscape = a?.let { p -> p.orientation == Orientation.LANDSCAPE }, battery = o.battery, asleep = o.standby, trouble = null) }
        }.also { runCatching { it.open() }.onFailure { e -> Journal.note("Gimbal", "Not opened: $e") } }
    }

    /** Lets go of the gimbal. It is still known. */
    fun close() { halt(); val o = osmo; osmo = null; o?.close(); all.value = GimbalState() }

    fun forget() { close(); prefs.change { copy(gimbal = null, gimbalName = null) } }

    private fun say(trouble: String) { all.value = GimbalState(trouble = trouble); Journal.note("Gimbal", trouble) }

    override fun move(speed: Way) { val s = toGimbal(speed); osmo?.move(s.yaw, s.pitch) }
    override fun turn(by: Way, seconds: Float) { val s = toGimbal(by); osmo?.turn(s.yaw, s.pitch, seconds) }
    override fun pace(each: (() -> Unit)?) { osmo?.run { smooth = each != null; beforeSend = each } }

    /** Turns the phone upright or on its side. */
    fun hold(landscape: Boolean) { osmo?.roll(if (landscape) Orientation.LANDSCAPE else Orientation.PORTRAIT) }

    private fun toGimbal(w: Way) = prefs.now.let { bend(w, front, it.flipPan, it.flipTilt) }

    companion object {
        /** Up to Android 11, a search over Bluetooth counts as a way to find out where the phone is. */
        val PERMISSIONS = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

        fun isGimbal(name: String) = name.startsWith("OM", ignoreCase = true) || name.contains("Osmo Mobile", ignoreCase = true) || name.startsWith("Osmo", ignoreCase = true) && !name.contains("Pocket", true) && !name.contains("Action", true)

        /**
         * From what the lens sees to what the gimbal counts. Its "up" is the screen leaning back, so that the lens beside the
         * screen looks up and the one on the back looks down. Panning is the same for both.
         */
        fun bend(w: Way, front: Boolean, flipPan: Boolean, flipTilt: Boolean) = Way(if (flipPan) -w.yaw else w.yaw, if (front != flipTilt) w.pitch else -w.pitch)
    }
}
