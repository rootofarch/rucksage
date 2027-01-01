package app.rucksage.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/** Verbindung, soweit sie Downloads betrifft. [metered]: mobile Daten, Hotspot oder WLAN mit Datenlimit. */
data class NetState(val online: Boolean, val metered: Boolean) {
    /** Darf ein Download jetzt laufen? [allowMetered]: von der Person ausdrücklich erlaubt */
    fun allows(allowMetered: Boolean): Boolean = !metered || allowMetered

    companion object {
        /** Kleinere Downloads starten ohne Rückfrage */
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

        /** Meldet jeden Wechsel der Verbindung, z.B. von WLAN auf mobile Daten */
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
