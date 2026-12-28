package com.elg.studly.adapters.primary.viewmodel

import com.elg.studly.application.ports.SessionRepository
import com.elg.studly.application.ports.SettingsRepository
import com.elg.studly.domain.model.Session
import com.elg.studly.domain.model.UserSettings
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun unlockedSessionIsAvailableBeforeTheFirstCollection() = runTest(dispatcher) {
        val unlocked = mockk<Session>()
        val sessions = MutableStateFlow<Session?>(unlocked)
        val repository = mockk<SessionRepository> { every { session } returns sessions }
        val preferences = mockk<SettingsRepository> { every { settings } returns MutableStateFlow(mockk<UserSettings>()) }

        val viewModel = AppViewModel(repository, preferences)

        assertEquals(unlocked, viewModel.session.value)
        sessions.value = null
        assertEquals(null, viewModel.session.value)
    }

    @Test
    fun sessionFlowIsExposed() = runTest(dispatcher) {
        val sessionFlow = MutableStateFlow<Session?>(null)
        val sessionRepository = mockk<SessionRepository> {
            every { session } returns sessionFlow
        }
        val settingsRepository = mockk<SettingsRepository> {
            every { settings } returns MutableStateFlow(mockk<UserSettings>(relaxed = true))
        }

        val viewModel = AppViewModel(sessionRepository, settingsRepository)
        
        val job = backgroundScope.launch { viewModel.session.collect {} }
        val expectedSession = Session("user", "token", Instant.now(), false, Instant.now(), Instant.now())
        sessionFlow.value = expectedSession
        
        advanceUntilIdle()
        
        assertEquals(expectedSession, viewModel.session.value)
    }

    @Test
    fun themeAndNavigationShareOneSettingsSubscription() = runTest(dispatcher) {
        val source = MutableStateFlow(mockk<UserSettings>())
        val session = mockk<SessionRepository> { every { session } returns MutableStateFlow(null) }
        val preferences = mockk<SettingsRepository> { every { settings } returns source }
        val viewModel = AppViewModel(session, preferences)

        repeat(2) { backgroundScope.launch { viewModel.settings.collect {} } }
        runCurrent()

        assertEquals(1, source.subscriptionCount.value)
        assertEquals(source.value, viewModel.settings.value)
    }

    @Test
    fun settingsFlowIsExposed() = runTest(dispatcher) {
        val expectedSettings = mockk<UserSettings>(relaxed = true)
        val settingsFlow = MutableStateFlow<UserSettings>(expectedSettings)
        val sessionRepository = mockk<SessionRepository> {
            every { session } returns MutableStateFlow(null)
        }
        val settingsRepository = mockk<SettingsRepository> {
            every { settings } returns settingsFlow
        }

        val viewModel = AppViewModel(sessionRepository, settingsRepository)
        val job = backgroundScope.launch { viewModel.settings.collect {} }
        
        advanceUntilIdle()
        
        assertEquals(expectedSettings, viewModel.settings.value)
    }
}
