package dev.sourovstore.moviehouse.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether the phone can reach anything at all.
 *
 * With no connection there is nothing to stream, so the app goes straight to Downloads
 * where whatever the viewer already has still plays. When the connection comes back it
 * says so and carries on; nothing is lost and nothing has to be restarted by hand.
 */
object Connectivity {
    var online by mutableStateOf(true); private set
    /** True once we have actually seen the connection drop, so the first launch is quiet. */
    var wasOffline by mutableStateOf(false); private set

    private var cm: ConnectivityManager? = null

    fun init(ctx: Context) {
        val manager = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        cm = manager
        online = check(manager)
        if (!online) wasOffline = true
        runCatching {
            manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { online = true }
                override fun onLost(network: Network) {
                    online = check(manager)
                    if (!online) wasOffline = true
                }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                }
            })
        }
    }

    fun acknowledgeReturn() { wasOffline = false }

    private fun check(manager: ConnectivityManager): Boolean {
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
