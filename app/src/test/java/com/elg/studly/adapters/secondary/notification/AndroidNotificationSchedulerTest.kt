package com.elg.studly.adapters.secondary.notification

import android.content.Context
import androidx.work.NetworkType
import androidx.work.OutOfQuotaPolicy
import androidx.work.Operation
import androidx.work.WorkManager
import androidx.work.impl.utils.futures.SettableFuture
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidNotificationSchedulerTest {
    @Test
    fun immediateSyncRunsAsRegularNetworkWorkBeforeAndroid12() {
        val legacy = studentSyncRequest(30).workSpec
        val modern = studentSyncRequest(31).workSpec

        assertFalse(legacy.expedited)
        assertEquals(NetworkType.CONNECTED, legacy.constraints.requiredNetworkType)
        assertTrue(modern.expedited)
        assertEquals(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST, modern.outOfQuotaPolicy)
        assertEquals(NetworkType.CONNECTED, modern.constraints.requiredNetworkType)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun reminderSchedulingWaitsForCancellationAndReportsItsFailure() = runTest {
        val context = mockk<Context>()
        val workManager = mockk<WorkManager>(relaxed = true)
        val pendingResult = SettableFuture.create<Operation.State.SUCCESS>()
        val operation = mockk<Operation> { every { result } returns pendingResult }
        mockkObject(WorkManager)
        every { WorkManager.getInstance(context) } returns workManager
        every { workManager.cancelAllWorkByTag(any()) } returns operation

        try {
            val scheduling = async {
                runCatching { AndroidNotificationScheduler(context).scheduleReminders(emptyList(), 0, 0) }
            }
            runCurrent()
            assertFalse(scheduling.isCompleted)

            val failure = IllegalStateException("work storage unavailable")
            pendingResult.setException(failure)

            val actual = scheduling.await().exceptionOrNull()
            assertEquals(failure.javaClass, actual?.javaClass)
            assertEquals(failure.message, actual?.message)
        } finally {
            unmockkObject(WorkManager)
        }
    }

    @Test
    fun cancelStudentSyncCancelsPeriodicImmediateAndReminderWork() = runTest {
        val context = mockk<Context>()
        val workManager = mockk<WorkManager>(relaxed = true)
        val completedResult = SettableFuture.create<Operation.State.SUCCESS>().apply { set(Operation.SUCCESS) }
        val completedOperation = mockk<Operation> {
            every { result } returns completedResult
        }
        mockkObject(WorkManager)
        every { WorkManager.getInstance(context) } returns workManager
        every { workManager.cancelUniqueWork(any()) } returns completedOperation
        every { workManager.cancelAllWorkByTag(any()) } returns completedOperation

        try {
            AndroidNotificationScheduler(context).cancelStudentSync()

            verify { workManager.cancelUniqueWork("student_sync") }
            verify { workManager.cancelUniqueWork("student_sync_now") }
            verify { workManager.cancelAllWorkByTag(EventReminderWorker.TAG) }
        } finally {
            unmockkObject(WorkManager)
        }
    }
}
