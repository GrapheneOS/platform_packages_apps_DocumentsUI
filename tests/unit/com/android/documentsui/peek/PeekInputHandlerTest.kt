/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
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

package com.android.documentsui.peek

import android.platform.test.annotations.EnableFlags
import android.platform.test.annotations.RequiresFlagsEnabled
import android.platform.test.flag.junit.DeviceFlagsValueProvider
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import androidx.recyclerview.selection.ItemDetailsLookup.ItemDetails
import androidx.recyclerview.selection.Selection
import androidx.recyclerview.selection.SelectionTracker
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.documentsui.Model
import com.android.documentsui.ModelId
import com.android.documentsui.base.DocumentInfo
import com.android.documentsui.base.UserId
import com.android.documentsui.dirlist.FocusHandler
import com.android.documentsui.dirlist.KeyboardEventListener
import com.android.documentsui.flags.Flags.FLAG_USE_MATERIAL3
import com.android.documentsui.flags.Flags.FLAG_USE_PEEK_PREVIEW_RO
import com.android.documentsui.rules.InstantTaskExecutorRule
import com.android.documentsui.rules.OverrideFlagsRule
import com.android.documentsui.testing.TestEventListener
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
@SmallTest
@EnableFlags(FLAG_USE_MATERIAL3)
@RequiresFlagsEnabled(FLAG_USE_PEEK_PREVIEW_RO)
class PeekInputHandlerTest {

    @get:Rule val instantTaskExecutorRule = InstantTaskExecutorRule()

    @get:Rule val setFlags = OverrideFlagsRule()

    @get:Rule val checkFlags = DeviceFlagsValueProvider.createCheckFlagsRule()

    private lateinit var peekController: PeekController
    private lateinit var model: Model
    private lateinit var selectionHelper: SelectionTracker<String>
    private lateinit var selection: Selection<String>
    private lateinit var focusHandler: FocusHandler
    private lateinit var handler: PeekInputHandler

    private lateinit var doc0: DocumentInfo
    private lateinit var doc1: DocumentInfo
    private lateinit var doc2: DocumentInfo
    private lateinit var modelId0: String
    private lateinit var modelId1: String
    private lateinit var modelId2: String

    private val delegateReturn = TestEventListener<Boolean>()
    private val delegate =
        object : KeyboardEventListener<ItemDetails<String>>() {
            override fun onKey(
                details: ItemDetails<String>?,
                keyCode: Int,
                event: KeyEvent,
            ): Boolean {
                delegateReturn.accept(true)
                return delegateReturn.lastValue
            }
        }

    @Before
    fun setUp() {
        peekController = mock()
        model = mock()
        selectionHelper = mock()
        focusHandler = mock()

        delegateReturn.reset()

        doc0 =
            DocumentInfo().apply {
                userId = UserId.of(0)
                authority = "test_authority"
                documentId = "doc_id_0"
            }
        doc1 =
            DocumentInfo().apply {
                userId = UserId.of(0)
                authority = "test_authority"
                documentId = "doc_id_1"
            }
        doc2 =
            DocumentInfo().apply {
                userId = UserId.of(0)
                authority = "test_authority"
                documentId = "doc_id_2"
            }

        modelId0 = ModelId.build(doc0.userId, doc0.authority, "doc_id_0")!!
        modelId1 = ModelId.build(doc1.userId, doc1.authority, "doc_id_1")!!
        modelId2 = ModelId.build(doc2.userId, doc2.authority, "doc_id_2")!!

        selection = mock()
        whenever(selectionHelper.selection).thenReturn(selection)
        whenever(selection.size()).thenReturn(1)
        whenever(selection.isEmpty).thenReturn(false)

        whenever(model.modelIds).thenReturn(arrayOf(modelId0, modelId1, modelId2))
        whenever(model.getDocument(modelId0)).thenReturn(doc0)
        whenever(model.getDocument(modelId1)).thenReturn(doc1)
        whenever(model.getDocument(modelId2)).thenReturn(doc2)

        handler = PeekInputHandler(peekController, model, selectionHelper, focusHandler, delegate)
    }

    @Test
    fun testSpacebar_togglesPreviewOn() {
        whenever(selection.iterator()).thenReturn(mutableListOf(modelId0).iterator())
        whenever(peekController.isPeekActive).thenReturn(false)

        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        assertTrue(handler.onKey(null, event.keyCode, event))

        verify(peekController).peekDocument(doc0)
        delegateReturn.assertNotCalled()
        verify(focusHandler, never()).focusDirectoryList()
    }

    @Test
    fun testSpacebar_togglesPreviewOff() {
        whenever(peekController.isPeekActive).thenReturn(true)

        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        assertTrue(handler.onKey(null, event.keyCode, event))

        verify(peekController).hide()
        delegateReturn.assertNotCalled()
    }

    @Test
    fun testOnKey_delegatesWhenNotHandled() {
        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)
        assertTrue(handler.onKey(null, event.keyCode, event))
        delegateReturn.assertCalled()
        delegateReturn.assertLastArgument(true)
    }

    @Test
    // TODO: (b/541953273) - Deal with multi-file selection. Current implementation should a no-op
    //  if more than a single file is selected.
    fun testSpacebar_multiSelectionNoOp() {
        whenever(selection.size()).thenReturn(2)
        whenever(peekController.isPeekActive).thenReturn(false)

        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        assertTrue(handler.onKey(null, event.keyCode, event))

        verify(peekController, never()).peekDocument(any())
        delegateReturn.assertNotCalled()
    }

    @Test
    fun testInactiveHandler_ignoresEvents() {
        whenever(peekController.isPeekActive).thenReturn(false)

        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)
        assertFalse(handler.onKeyDown(event.keyCode, event))
        verify(focusHandler, never()).focusDirectoryList()
    }

    @Test
    fun testDismissal_hidesFragment() {
        whenever(peekController.isPeekActive).thenReturn(true)

        val escEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE)
        assertTrue(handler.onKeyDown(escEvent.keyCode, escEvent))
        verify(peekController).hide()
    }

    @Test
    fun testDispatchKeyEvent_escape_whenActive_consumesDownAndUp() {
        whenever(peekController.isPeekActive).thenReturn(true)

        val downEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE)
        assertTrue(handler.dispatchKeyEvent(downEvent))
        verify(peekController).hide()

        // Peek overlay becomes inactive after hide() is called
        whenever(peekController.isPeekActive).thenReturn(false)

        val upEvent = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE)
        assertTrue(handler.dispatchKeyEvent(upEvent))
    }

    @Test
    fun testDispatchKeyEvent_escape_whenInactive_ignoredOnDownAndUp() {
        whenever(peekController.isPeekActive).thenReturn(false)

        val downEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE)
        assertFalse(handler.dispatchKeyEvent(downEvent))
        verify(peekController, never()).hide()

        val upEvent = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE)
        assertFalse(handler.dispatchKeyEvent(upEvent))
    }

    @Test
    fun testDispatchKeyEvent_whenActive_delegatesDownToOnKeyDown() {
        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(selection.iterator()).thenReturn(mutableListOf(modelId0).iterator())

        val eventRight = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(handler.dispatchKeyEvent(eventRight))
        verify(peekController).updateDocument(doc1)

        val eventRightUp = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertFalse(handler.dispatchKeyEvent(eventRightUp))
    }

    @Test
    fun testDispatchKeyEvent_whenInactive_ignoresEvents() {
        whenever(peekController.isPeekActive).thenReturn(false)

        val eventRight = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertFalse(handler.dispatchKeyEvent(eventRight))
        verify(peekController, never()).updateDocument(any())
    }

    @Test
    fun testNavigateForward() {
        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(selection.iterator()).thenReturn(mutableListOf(modelId0).iterator())

        val eventRight = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(handler.onKeyDown(eventRight.keyCode, eventRight))

        verify(selectionHelper).clearSelection()
        verify(selectionHelper).select(modelId1)
        verify(focusHandler).updateFocusPosition(modelId1)
        verify(peekController).updateDocument(doc1)
    }

    @Test
    fun testNavigateForward_boundary() {
        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(selection.iterator()).thenReturn(mutableListOf(modelId2).iterator())

        val eventDown = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(handler.onKeyDown(eventDown.keyCode, eventDown))

        verify(selectionHelper, never()).clearSelection()
        verify(selectionHelper, never()).select(any())
        verify(focusHandler, never()).updateFocusPosition(any())
        verify(peekController, never()).updateDocument(any())
    }

    @Test
    fun testNavigateBackward() {
        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(selection.iterator()).thenReturn(mutableListOf(modelId1).iterator())

        val eventLeft = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue(handler.onKeyDown(eventLeft.keyCode, eventLeft))

        verify(selectionHelper).clearSelection()
        verify(selectionHelper).select(modelId0)
        verify(focusHandler).updateFocusPosition(modelId0)
        verify(peekController).updateDocument(doc0)
    }

    @Test
    fun testNavigateBackward_boundary() {
        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(selection.iterator()).thenReturn(mutableListOf(modelId0).iterator())

        val eventUp = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)
        assertTrue(handler.onKeyDown(eventUp.keyCode, eventUp))

        verify(selectionHelper, never()).clearSelection()
        verify(selectionHelper, never()).select(any())
        verify(focusHandler, never()).updateFocusPosition(any())
        verify(peekController, never()).updateDocument(any())
    }

    @Test
    fun testUnrelatedKeys_areIgnored() {
        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(selection.iterator()).thenReturn(mutableListOf(modelId1).iterator())

        val eventA = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)
        assertFalse(handler.onKeyDown(eventA.keyCode, eventA))

        verify(selectionHelper, never()).clearSelection()
        verify(selectionHelper, never()).select(any())
        verify(focusHandler, never()).updateFocusPosition(any())
        verify(peekController, never()).updateDocument(any())
    }

    @Test
    @UiThreadTest
    fun testTabKey_loopsFocusForward() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val container = FrameLayout(context)
        val view1 =
            View(context).apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }
        val view2 =
            View(context).apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }
        container.addView(view1)
        container.addView(view2)

        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(peekController.peekContainer).thenReturn(container)

        // Focus the last view in the container
        view2.requestFocus()
        assertTrue(view2.isFocused)

        val tabEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TAB)
        assertTrue(handler.onKeyDown(tabEvent.keyCode, tabEvent))

        // Focus should have looped back to the first view
        assertTrue(view1.isFocused)
        assertFalse(view2.isFocused)
    }

    @Test
    @UiThreadTest
    fun testTabKey_loopsFocusBackward() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val container = FrameLayout(context)
        val view1 =
            View(context).apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }
        val view2 =
            View(context).apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }
        container.addView(view1)
        container.addView(view2)

        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(peekController.peekContainer).thenReturn(container)

        // Focus the first view in the container
        view1.requestFocus()
        assertTrue(view1.isFocused)

        // Shift + Tab event
        val shiftTabEvent =
            KeyEvent(
                0,
                0,
                KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_TAB,
                0,
                KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON,
            )
        assertTrue(handler.onKeyDown(shiftTabEvent.keyCode, shiftTabEvent))

        // Focus should have looped around to the last view
        assertTrue(view2.isFocused)
        assertFalse(view1.isFocused)
    }

    @Test
    @UiThreadTest
    fun testTabKey_doesNotLoopWhenNextFocusIsWithinContainer() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val container = FrameLayout(context)
        val view1 =
            View(context).apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }
        val view2 =
            View(context).apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }
        container.addView(view1)
        container.addView(view2)

        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(peekController.peekContainer).thenReturn(container)

        // Focus the first view in the container
        view1.requestFocus()
        assertTrue(view1.isFocused)

        val tabEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TAB)
        // Should return true because it programmatically moves focus to view2 inside the container
        assertTrue(handler.onKeyDown(tabEvent.keyCode, tabEvent))

        // Focus should have changed to view2
        assertTrue(view2.isFocused)
        assertFalse(view1.isFocused)
    }

    @Test
    @UiThreadTest
    fun testTabKey_focusOutsideContainer_movesFocusIntoContainer() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rootLayout = FrameLayout(context)
        val externalView =
            View(context).apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }
        val container = FrameLayout(context)
        val view1 =
            View(context).apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }
        val view2 =
            View(context).apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }

        rootLayout.addView(externalView)
        rootLayout.addView(container)
        container.addView(view1)
        container.addView(view2)

        whenever(peekController.isPeekActive).thenReturn(true)
        whenever(peekController.peekContainer).thenReturn(container)

        // Focus the external view (outside container)
        externalView.requestFocus()
        assertTrue(externalView.isFocused)

        val tabEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TAB)
        assertTrue(handler.onKeyDown(tabEvent.keyCode, tabEvent))

        // Focus should have moved to the first focusable view inside the container
        assertTrue(view1.isFocused)
        assertFalse(externalView.isFocused)
    }
}
