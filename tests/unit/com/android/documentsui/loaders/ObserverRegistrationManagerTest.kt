/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (new "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.documentsui.loaders

import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.documentsui.ContentLock
import com.android.documentsui.LockingContentObserver
import com.android.documentsui.base.ContentResolverWrapper
import com.android.documentsui.flags.Flags.FLAG_OBSERVE_URI
import com.android.documentsui.rules.OverrideFlagsRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
@SmallTest
class ObserverRegistrationManagerTest {

    @get:Rule val setFlags = OverrideFlagsRule()

    private lateinit var mockResolverWrapper: ContentResolverWrapper
    private lateinit var observer: LockingContentObserver
    private lateinit var observerRegistrationManager: ObserverRegistrationManager

    private val testUri1 = Uri.parse("content://com.android.test/folder1")
    private val testUri2 = Uri.parse("content://com.android.test/folder2")

    @Before
    fun setUp() {
        mockResolverWrapper = mock()
        val lock = ContentLock()
        observer = LockingContentObserver(lock) {}
        observerRegistrationManager = ObserverRegistrationManager(observer, mockResolverWrapper)
    }

    @After
    fun tearDown() {
        observerRegistrationManager.stopObservingAll()
    }

    private fun createMockCursor(notificationUri: Uri? = null): Cursor {
        val mockCursor = mock<Cursor>()
        val extras = notificationUri?.let {
            Bundle().apply { putParcelable(ObserverRegistrationManager.EXTRA_NOTIFICATION_URI, it) }
        }
        whenever(mockCursor.extras).thenReturn(extras)
        return mockCursor
    }

    /**
     * Verifies that an [ObserverProxy] was registered on [mockResolverWrapper] for the given [uri],
     * asserts that the captured proxy wraps [observer], and returns the registered [ObserverProxy].
     */
    private fun verifyResolverRegistration(
        uri: Uri,
        times: Int = 1,
    ): ObserverRegistrationManager.ObserverProxy {
        val captor = argumentCaptor<ContentObserver>()
        verify(mockResolverWrapper, times(times))
            .registerContentObserver(eq(uri), eq(true), captor.capture())
        val proxyObserver = captor.lastValue as ObserverRegistrationManager.ObserverProxy
        assertEquals(observer, proxyObserver.target)
        return proxyObserver
    }

    /**
     * Verifies that an [ObserverProxy] was registered on [cursor], asserts that the captured proxy
     * wraps [observer], and returns the registered [ObserverProxy].
     */
    private fun verifyCursorRegistration(
        cursor: Cursor,
        times: Int = 1,
    ): ObserverRegistrationManager.ObserverProxy {
        val captor = argumentCaptor<ContentObserver>()
        verify(cursor, times(times)).registerContentObserver(captor.capture())
        val proxyObserver = captor.lastValue as ObserverRegistrationManager.ObserverProxy
        assertEquals(observer, proxyObserver.target)
        return proxyObserver
    }

    @Test
    @EnableFlags(FLAG_OBSERVE_URI)
    fun onInFlight_withNotificationUri_registersOnContentResolver() {
        val mockCursor = createMockCursor(testUri1)

        observerRegistrationManager.onInFlight(mockCursor)

        verifyResolverRegistration(testUri1)
        verify(mockCursor, never()).registerContentObserver(any())
    }

    @Test
    @DisableFlags(FLAG_OBSERVE_URI)
    fun onInFlight_flagDisabled_withNotificationUri_registersOnCursor() {
        val mockCursor = createMockCursor(testUri1)

        observerRegistrationManager.onInFlight(mockCursor)

        verifyCursorRegistration(mockCursor)
        verify(mockResolverWrapper, never()).registerContentObserver(any(), any(), any())
    }

    @Test
    fun onInFlight_withoutNotificationUri_registersOnCursor() {
        val mockCursor = createMockCursor(null)

        observerRegistrationManager.onInFlight(mockCursor)

        verifyCursorRegistration(mockCursor)
        verify(mockResolverWrapper, never()).registerContentObserver(any(), anyBoolean(), any())
    }

    @Test
    fun onInFlight_nullCursor_doesNotCrash() {
        // Verify that passing a null cursor succeeds without throwing an exception.
        val result = runCatching { observerRegistrationManager.onInFlight(null) }

        assertTrue(result.isSuccess)
        verify(mockResolverWrapper, never()).registerContentObserver(any(), anyBoolean(), any())
    }

    @Test
    fun onInFlight_cursorExtrasThrowsException_skipsObserverRegistration() {
        val mockCursor = mock<Cursor>()
        whenever(mockCursor.extras).thenThrow(RuntimeException("DeadObjectException"))

        observerRegistrationManager.onInFlight(mockCursor)

        verify(mockResolverWrapper, never()).registerContentObserver(any(), any(), any())
        verify(mockCursor, never()).registerContentObserver(any())
    }

    @Test
    @EnableFlags(FLAG_OBSERVE_URI)
    fun onInFlight_sameCursor_createsDistinctProxyObservers() {
        val mockCursor = createMockCursor(testUri1)

        observerRegistrationManager.onInFlight(mockCursor)
        val proxyObserver1 = verifyResolverRegistration(testUri1, times = 1)

        observerRegistrationManager.onInFlight(mockCursor)
        val proxyObserver2 = verifyResolverRegistration(testUri1, times = 2)

        // Each call to onInFlight creates a separate proxy observer instance even for the same
        // cursor.
        assertNotEquals(proxyObserver1, proxyObserver2)
    }

    @Test
    @EnableFlags(FLAG_OBSERVE_URI)
    fun onDelivered_unregistersPreviousObserver() {
        val mockCursor1 = createMockCursor(testUri1)
        val mockCursor2 = createMockCursor(testUri2)

        // Deliver cursor 1.
        observerRegistrationManager.onInFlight(mockCursor1)
        observerRegistrationManager.onDelivered()
        val proxyObserver1 = verifyResolverRegistration(testUri1)

        // Deliver cursor 2.
        observerRegistrationManager.onInFlight(mockCursor2)
        val proxyObserver2 = verifyResolverRegistration(testUri2, times = 1)
        observerRegistrationManager.onDelivered()

        // Unregisters the previous delivered observer while keeping the new observer registered.
        verify(mockResolverWrapper).unregisterContentObserver(proxyObserver1)
        verify(mockResolverWrapper, never()).unregisterContentObserver(proxyObserver2)
    }

    @Test
    @DisableFlags(FLAG_OBSERVE_URI)
    fun onDelivered_flagDisabled_withNotificationUri_unregistersPreviousObserver() {
        val mockCursor1 = createMockCursor(testUri1)
        val mockCursor2 = createMockCursor(testUri2)

        // Deliver cursor 1 when flag is disabled.
        observerRegistrationManager.onInFlight(mockCursor1)
        val proxyObserver1 = verifyCursorRegistration(mockCursor1)
        observerRegistrationManager.onDelivered()

        // Deliver cursor 2 when flag is disabled.
        observerRegistrationManager.onInFlight(mockCursor2)
        observerRegistrationManager.onDelivered()

        // Unregisters cursor 1 directly from the cursor, never from ContentResolver.
        verify(mockCursor1).unregisterContentObserver(proxyObserver1)
        verify(mockResolverWrapper, never()).unregisterContentObserver(any())
    }

    @Test
    fun onDelivered_withoutNotificationUri_unregistersPreviousObserver() {
        val mockCursor1 = createMockCursor(null)
        val mockCursor2 = createMockCursor(testUri1)

        // Deliver cursor 1 without a notification URI.
        observerRegistrationManager.onInFlight(mockCursor1)
        val proxyObserver1 = verifyCursorRegistration(mockCursor1)
        observerRegistrationManager.onDelivered()

        // Deliver cursor 2.
        observerRegistrationManager.onInFlight(mockCursor2)
        observerRegistrationManager.onDelivered()

        // Unregisters the previous observer directly from the cursor.
        verify(mockCursor1).unregisterContentObserver(proxyObserver1)
    }

    @Test
    fun onDelivered_withoutInFlight_keepsPreviousObserverRegistered() {
        val mockCursor1 = createMockCursor(null)

        // Deliver cursor 1 without a notification URI.
        observerRegistrationManager.onInFlight(mockCursor1)
        verifyCursorRegistration(mockCursor1)
        observerRegistrationManager.onDelivered()

        // Calling onDelivered without a new in-flight query keeps the previous observer registered.
        observerRegistrationManager.onDelivered()

        verify(mockCursor1, never()).unregisterContentObserver(any())
    }

    @Test
    @EnableFlags(FLAG_OBSERVE_URI)
    fun onCanceled_unregistersInFlightObserver() {
        val mockCursor1 = createMockCursor(testUri1)
        val mockCursor2 = createMockCursor(testUri2)

        // Deliver cursor 1.
        observerRegistrationManager.onInFlight(mockCursor1)
        observerRegistrationManager.onDelivered()
        val proxyObserver1 = verifyResolverRegistration(testUri1)

        // Set cursor 2 in-flight, then cancel it.
        observerRegistrationManager.onInFlight(mockCursor2)
        val proxyObserver2 = verifyResolverRegistration(testUri2, times = 1)
        observerRegistrationManager.onCanceled()

        // Unregisters the cancelled in-flight observer while keeping the delivered observer
        // registered.
        verify(mockResolverWrapper).unregisterContentObserver(proxyObserver2)
        verify(mockResolverWrapper, never()).unregisterContentObserver(proxyObserver1)
    }

    @Test
    fun onCanceled_withoutInFlight_keepsPreviousObserverRegistered() {
        val mockCursor1 = createMockCursor(null)

        // Deliver cursor 1 without a notification URI.
        observerRegistrationManager.onInFlight(mockCursor1)
        verifyCursorRegistration(mockCursor1)
        observerRegistrationManager.onDelivered()

        // Calling onCanceled when no query is in-flight keeps the delivered observer registered.
        observerRegistrationManager.onCanceled()

        verify(mockCursor1, never()).unregisterContentObserver(any())
    }

    @Test
    @DisableFlags(FLAG_OBSERVE_URI)
    fun onCanceled_flagDisabled_withNotificationUri_unregistersInFlightObserver() {
        val mockCursor1 = createMockCursor(testUri1)

        // Set cursor 1 in-flight when flag is disabled.
        observerRegistrationManager.onInFlight(mockCursor1)
        val proxyObserver1 = verifyCursorRegistration(mockCursor1)
        observerRegistrationManager.onCanceled()

        // Unregisters the in-flight cursor directly from the cursor, never from ContentResolver.
        verify(mockCursor1).unregisterContentObserver(proxyObserver1)
        verify(mockResolverWrapper, never()).unregisterContentObserver(any())
    }

    @Test
    fun onCanceled_withoutNotificationUri_unregistersInFlightObserver() {
        val mockCursor1 = createMockCursor(null)

        // Set cursor 1 without a notification URI in-flight, then cancel.
        observerRegistrationManager.onInFlight(mockCursor1)
        val proxyObserver1 = verifyCursorRegistration(mockCursor1)
        observerRegistrationManager.onCanceled()

        // Unregisters the cancelled in-flight observer directly from the cursor.
        verify(mockCursor1).unregisterContentObserver(proxyObserver1)
    }

    @Test
    @EnableFlags(FLAG_OBSERVE_URI)
    fun stopObservingAll_clearsAllRegistrations() {
        val mockUriCursor = createMockCursor(testUri1)
        val mockDirectCursor = createMockCursor(null)

        observerRegistrationManager.onInFlight(mockUriCursor)
        val proxyObserver1 = verifyResolverRegistration(testUri1)
        observerRegistrationManager.onDelivered()

        observerRegistrationManager.onInFlight(mockDirectCursor)
        val proxyObserver2 = verifyCursorRegistration(mockDirectCursor)

        observerRegistrationManager.stopObservingAll()

        // Unregisters all active observers across ContentResolver and direct cursors.
        verify(mockResolverWrapper).unregisterContentObserver(proxyObserver1)
        verify(mockDirectCursor).unregisterContentObserver(proxyObserver2)
    }
}
