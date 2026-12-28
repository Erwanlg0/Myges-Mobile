package com.elg.studly.adapters.secondary.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidNetworkMonitorTest {
    private val manager = mockk<ConnectivityManager>(relaxed = true)
    private val context = mockk<Context> {
        every { getSystemService(ConnectivityManager::class.java) } returns manager
    }
    private val monitor = AndroidNetworkMonitor(context)

    @Test
    fun internetNetworkDoesNotRequireAndroidValidation() = runTest {
        val network = mockk<Network>()
        val capabilities = mockk<NetworkCapabilities>(relaxed = true)
        every { manager.activeNetwork } returns network
        every { manager.getNetworkCapabilities(network) } returns capabilities
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns true

        assertTrue(monitor.isOnline.first())
    }

    @Test
    fun noDefaultNetworkIsOffline() = runTest {
        every { manager.activeNetwork } returns null

        assertFalse(monitor.isOnline.first())
    }

    @Test
    fun connectivityFollowsPortalLoginAndNetworkLoss() = runTest {
        val callback = slot<ConnectivityManager.NetworkCallback>()
        every { manager.registerDefaultNetworkCallback(capture(callback)) } returns Unit
        every { manager.activeNetwork } returns null
        val network = mockk<Network>()
        val capabilities = mockk<NetworkCapabilities>()
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns true
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) } returns false
        val states = monitor.isOnline.produceIn(backgroundScope)
        assertFalse(states.receive())
        callback.captured.onCapabilitiesChanged(network, capabilities)
        assertTrue(states.receive())
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) } returns true
        callback.captured.onCapabilitiesChanged(network, capabilities)
        assertFalse(states.receive())
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) } returns false
        callback.captured.onCapabilitiesChanged(network, capabilities)
        assertTrue(states.receive())
        callback.captured.onLost(network)
        assertFalse(states.receive())
    }
}
