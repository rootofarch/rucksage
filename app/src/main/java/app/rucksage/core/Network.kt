package app.rucksage.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/** Connection as far as downloads are concerned. [metered]: mobile data, hotspot or Wi-Fi with a data limit. */
data class NetState(val online: Boolean, val metered: Boolean) {
    /** May a download run now? [allowMetered]: explicitly allowed by the person */
    fun allows(allowMetered: Boolean): Boolean = !metered || allowMetered

    companion object {
        /** Smaller downloads start without asking */
        const val ASK_ABOVE_BYTES = 10_000_000L

        fun of(caps: NetworkCapabilities?): NetState {
            val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            return NetState(online, online && !caps!!.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
        }

        fun now(ctx: Context): NetState = try {
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            of(cm.getNetworkCapabilities(cm.activeNetwork))
        } catch (e: Exception) {
            NetState(online = true, metered = false)
        }

        /** Reports every change of the connection, e.g. from Wi-Fi to mobile data */
        fun watch(ctx: Context, onChange: (NetState) -> Unit) {
            try {
                ctx.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    private var last: NetState? = null

                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = report(of(caps))
                    override fun onLost(network: Network) = report(NetState(online = false, metered = false))

                    private fun report(s: NetState) {
                        if (s == last) return
                        last = s
                        onChange(s)
                    }
                })
            } catch (_: Exception) {
            }
        }
    }
}
