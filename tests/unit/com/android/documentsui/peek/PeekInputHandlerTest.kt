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
import com.android.documentsui.dirlist.KeyboardEventListener
import com.android.documentsui.flags.Flags.FLAG_USE_MATERIAL3
import com.android.documentsui.flags.Flags.FLAG_USE_PEEK_PREVIEW_RO
import com.android.documentsui.rules.InstantTaskExecutorRule
import com.android.documentsui.rules.OverrideFlagsRule
import com.android.documentsui.testing.TestEventListener
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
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
    private lateinit var handler: PeekInputHandler
    private lateinit var peekFragment: TestPeekFragment

    private lateinit var doc0: DocumentInfo
    private lateinit var modelId0: String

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
        peekFragment = TestPeekFragment()

        delegateReturn.reset()

        doc0 =
            DocumentInfo().apply {
                userId = UserId.of(0)
                authority = "test_authority"
                documentId = "doc_id_0"
            }

        modelId0 = ModelId.build(doc0.userId, doc0.authority, "doc_id_0")!!

        handler = PeekInputHandler(fm, model, selectionHelper, delegate)
    }

    @Test
    fun testSpacebar_togglesPreviewOn() {
        whenever(fm.findFragmentById(R.id.peek_overlay)).thenReturn(peekFragment)
        val selection = mock<Selection<String>>()
        whenever(selectionHelper.selection).thenReturn(selection)
        whenever(selection.size()).thenReturn(1)
        whenever(selection.iterator()).thenReturn(mutableListOf(modelId0).iterator())
        whenever(model.getDocument(modelId0)).thenReturn(doc0)

        // Ensure overlay is hidden first.
        peekFragment.hide()
        peekFragment.currentDoc.reset()

        // Trigger the peek overlay to be active.
        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        assertTrue(handler.onKey(null, event.keyCode, event))

        peekFragment.currentDoc.assertCalled()
        peekFragment.currentDoc.assertLastArgument(doc0)
        delegateReturn.assertNotCalled()
    }

    @Test
    fun testSpacebar_togglesPreviewOff() {
        whenever(fm.findFragmentById(R.id.peek_overlay)).thenReturn(peekFragment)

        // Ensure overlay is shown first.
        peekFragment.show(doc0)
        peekFragment.currentDoc.reset()

        // Trigger the peek overlay to be inactive.
        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        assertTrue(handler.onKey(null, event.keyCode, event))

        peekFragment.currentDoc.assertCalled()
        peekFragment.currentDoc.assertLastArgument(null)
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
        whenever(fm.findFragmentById(R.id.peek_overlay)).thenReturn(peekFragment)
        val selection = mock<Selection<String>>()
        whenever(selectionHelper.selection).thenReturn(selection)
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
}
