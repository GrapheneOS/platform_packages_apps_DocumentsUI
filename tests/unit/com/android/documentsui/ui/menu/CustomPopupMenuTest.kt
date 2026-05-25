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

package com.android.documentsui.ui.menu

import android.content.Context
import android.platform.test.annotations.EnableFlags
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.widget.PopupWindow
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.documentsui.R
import com.android.documentsui.flags.Flags.FLAG_USE_MATERIAL3
import com.android.documentsui.rules.OverrideFlagsRule
import com.android.documentsui.testing.TestMenu
import com.android.documentsui.util.Material3Config.Companion.getRes
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify

@RunWith(AndroidJUnit4::class)
@SmallTest
// use_material3 flag is required to inflate the M3-specific XML in the class.
@EnableFlags(FLAG_USE_MATERIAL3)
class CustomPopupMenuTest {

    @get:Rule val overrideFlagsRule = OverrideFlagsRule()

    private lateinit var context: Context
    private lateinit var menu: Menu
    private lateinit var anchor: View
    private lateinit var customPopupMenu: CustomPopupMenu

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        context.setTheme(getRes(R.style.DocumentsTheme))
        context.theme.applyStyle(getRes(R.style.DocumentsDefaultTheme), false)

        menu = TestMenu.create(1, 2, 3)
        anchor = mock(View::class.java)
        customPopupMenu = CustomPopupMenu(context, menu, anchor)
    }

    @Test
    fun testInit() {
        val popup = customPopupMenu.getPopupWindow()
        assertNotNull(popup)
        assertTrue(popup!!.isOutsideTouchable)
        assertTrue(popup.overlapAnchor)
    }

    @Test
    fun testShowOverflowMenu() {
        val mockPopupWindow = mock(PopupWindow::class.java)
        customPopupMenu.setPopupWindowForTesting(mockPopupWindow)
        customPopupMenu.showOverflowMenu()
        verify(mockPopupWindow).showAsDropDown(eq(anchor), eq(0), eq(0), eq(Gravity.END))
    }

    @Test
    fun testShowContextMenu() {
        val mockPopupWindow = mock(PopupWindow::class.java)
        customPopupMenu.setPopupWindowForTesting(mockPopupWindow)
        customPopupMenu.showContextMenu(10, 20)
        verify(mockPopupWindow).showAsDropDown(eq(anchor), eq(10), eq(20))
    }

    @Test
    fun testSetOverlapAnchor() {
        customPopupMenu.setOverlapAnchor(false)
        assertFalse(customPopupMenu.getPopupWindow()!!.overlapAnchor)

        customPopupMenu.setOverlapAnchor(true)
        assertTrue(customPopupMenu.getPopupWindow()!!.overlapAnchor)
    }

    @Test
    fun testAnchorDetached_dismisses() {
        val mockAnchor = mock(View::class.java)
        val captor = ArgumentCaptor.forClass(View.OnAttachStateChangeListener::class.java)

        val popup = CustomPopupMenu(context, menu, mockAnchor)
        verify(mockAnchor).addOnAttachStateChangeListener(captor.capture())

        val mockPopup = mock(PopupWindow::class.java)
        popup.setPopupWindowForTesting(mockPopup)

        captor.value.onViewDetachedFromWindow(mockAnchor)
        verify(mockPopup).dismiss()
    }
}
