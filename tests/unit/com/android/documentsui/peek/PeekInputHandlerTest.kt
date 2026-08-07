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
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.selection.ItemDetailsLookup.ItemDetails
import androidx.recyclerview.selection.Selection
import androidx.recyclerview.selection.SelectionTracker
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.documentsui.Model
import com.android.documentsui.ModelId
import com.android.documentsui.R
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

    private lateinit var fm: FragmentManager
    private lateinit var model: Model
    private lateinit var selectionHelper: SelectionTracker<String>
    private lateinit var selection: Selection<String>
    private lateinit var focusHandler: FocusHandler
    private lateinit var handler: PeekInputHandler
    private lateinit var peekFragment: TestPeekFragment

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
        fm = mock()
        model = mock()
        selectionHelper = mock()
        focusHandler = mock()
        peekFragment = TestPeekFragment()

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

        whenever(fm.findFragmentById(R.id.peek_overlay)).thenReturn(peekFragment)

        selection = mock()
        whenever(selectionHelper.selection).thenReturn(selection)
        whenever(selection.size()).thenReturn(1)
        whenever(selection.isEmpty).thenReturn(false)

        whenever(model.modelIds).thenReturn(arrayOf(modelId0, modelId1, modelId2))
        whenever(model.getDocument(modelId0)).thenReturn(doc0)
        whenever(model.getDocument(modelId1)).thenReturn(doc1)
        whenever(model.getDocument(modelId2)).thenReturn(doc2)

        handler = PeekInputHandler(fm, model, selectionHelper, focusHandler, delegate)
    }

    @Test
    fun testSpacebar_togglesPreviewOn() {
        whenever(selection.iterator()).thenReturn(mutableListOf(modelId0).iterator())

        // Ensure overlay is hidden first.
        peekFragment.hide()
        peekFragment.currentDoc.reset()

        // Trigger the peek overlay to be active.
        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        assertTrue(handler.onKey(null, event.keyCode, event))

        peekFragment.currentDoc.assertCalled()
        peekFragment.currentDoc.assertLastArgument(doc0)
        delegateReturn.assertNotCalled()
        verify(focusHandler, never()).focusDirectoryList()
    }

    @Test
    fun testSpacebar_togglesPreviewOff() {
        // Ensure overlay is shown first.
        peekFragment.show(doc0)
        peekFragment.currentDoc.reset()

        // Trigger the peek overlay to be inactive.
        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        assertTrue(handler.onKey(null, event.keyCode, event))

        peekFragment.currentDoc.assertCalled()
        peekFragment.currentDoc.assertLastArgument(null)
        delegateReturn.assertNotCalled()
        verify(focusHandler).focusDirectoryList()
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

        // Ensure overlay is hidden first.
        peekFragment.hide()
        peekFragment.currentDoc.reset()

        // Trigger the peek overlay to be active.
        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        assertTrue(handler.onKey(null, event.keyCode, event))

        peekFragment.currentDoc.assertNotCalled()
        delegateReturn.assertNotCalled()
    }

    @Test
    fun testInactiveHandler_ignoresEvents() {
        peekFragment.hide()

        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)
        assertFalse(handler.onKeyDown(event.keyCode, event))
        verify(focusHandler, never()).focusDirectoryList()
    }

    @Test
    fun testDismissal_hidesFragment() {
        // Ensure overlay is shown first.
        peekFragment.show(doc0)
        peekFragment.currentDoc.reset()

        val escEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE)
        assertTrue(handler.onKeyDown(escEvent.keyCode, escEvent))
        assertTrue(peekFragment.isOverlayHidden)
        peekFragment.currentDoc.assertCalled()
        peekFragment.currentDoc.assertLastArgument(null)
        verify(focusHandler).focusDirectoryList()
    }

    @Test
    fun testNavigateForward() {
        peekFragment.show(doc0)
        peekFragment.currentDoc.reset()

        whenever(selection.iterator()).thenReturn(mutableListOf(modelId0).iterator())

        val eventRight = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(handler.onKeyDown(eventRight.keyCode, eventRight))

        verify(selectionHelper).clearSelection()
        verify(selectionHelper).select(modelId1)
        verify(focusHandler).updateFocusPosition(modelId1)
        peekFragment.currentDoc.assertCalled()
        peekFragment.currentDoc.assertLastArgument(doc1)
    }

    @Test
    fun testNavigateForward_boundary() {
        peekFragment.show(doc2)
        peekFragment.currentDoc.reset()

        whenever(selection.iterator()).thenReturn(mutableListOf(modelId2).iterator())

        val eventDown = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(handler.onKeyDown(eventDown.keyCode, eventDown))

        // Verify no op since this is the final file in the directory list.
        verify(selectionHelper, never()).clearSelection()
        verify(selectionHelper, never()).select(any())
        verify(focusHandler, never()).updateFocusPosition(any())
        peekFragment.currentDoc.assertNotCalled()
    }

    @Test
    fun testNavigateBackward() {
        peekFragment.show(doc1)
        peekFragment.currentDoc.reset()

        whenever(selection.iterator()).thenReturn(mutableListOf(modelId1).iterator())

        val eventLeft = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue(handler.onKeyDown(eventLeft.keyCode, eventLeft))

        verify(selectionHelper).clearSelection()
        verify(selectionHelper).select(modelId0)
        verify(focusHandler).updateFocusPosition(modelId0)
        peekFragment.currentDoc.assertCalled()
        peekFragment.currentDoc.assertLastArgument(doc0)
    }

    @Test
    fun testNavigateBackward_boundary() {
        peekFragment.show(doc0)
        peekFragment.currentDoc.reset()

        whenever(selection.iterator()).thenReturn(mutableListOf(modelId0).iterator())

        val eventUp = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)
        assertTrue(handler.onKeyDown(eventUp.keyCode, eventUp))

        // Verify no op since this is the first file in the directory list.
        verify(selectionHelper, never()).clearSelection()
        verify(selectionHelper, never()).select(any())
        verify(focusHandler, never()).updateFocusPosition(any())
        peekFragment.currentDoc.assertNotCalled()
    }

    @Test
    fun testUnrelatedKeys_areIgnored() {
        peekFragment.show(doc1)
        peekFragment.currentDoc.reset()

        whenever(selection.iterator()).thenReturn(mutableListOf(modelId1).iterator())

        val eventA = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)
        assertFalse(handler.onKeyDown(eventA.keyCode, eventA))

        verify(selectionHelper, never()).clearSelection()
        verify(selectionHelper, never()).select(any())
        verify(focusHandler, never()).updateFocusPosition(any())
        peekFragment.currentDoc.assertNotCalled()
    }
}
