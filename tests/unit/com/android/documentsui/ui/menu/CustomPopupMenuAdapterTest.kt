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
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.documentsui.R
import com.android.documentsui.testing.TestMenu
import com.android.documentsui.testing.TestMenuItem
import com.android.documentsui.util.Material3Config.Companion.getRes
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
@SmallTest
class CustomPopupMenuAdapterTest {

    private lateinit var context: Context
    private lateinit var listener: CustomPopupMenuAdapter.OnItemClickListener

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        context.setTheme(getRes(R.style.DocumentsTheme))
        context.theme.applyStyle(getRes(R.style.DocumentsDefaultTheme), false)

        listener = mock(CustomPopupMenuAdapter.OnItemClickListener::class.java)
    }

    @Test
    fun testItems() {
        // Create a menu with only 0 item in the default group (Menu.None).
        val menu = TestMenu.create(0)
        menu.findItem(0).setTitle("Item 0")

        // Construct menu items manually because we need to set the group id.
        val item1 = TestMenuItem.create(/* groupId= */ 11, /* id= */ 1)
        item1.setTitle("Item 1")
        val item2 = TestMenuItem.create(/* groupId= */ 22, /* id= */ 2)
        item2.setTitle("Item 2")
        item2.setVisible(false)
        val item3 = TestMenuItem.create(/* groupId= */ 33, /* id= */ 3)
        item3.setTitle("Item 3")
        val item4 = TestMenuItem.create(/* groupId= */ 33, /* id= */ 4)
        item4.setTitle("Item 4")
        item4.setEnabled(false)
        val item5 = TestMenuItem.create(/* groupId= */ 44, /* id= */ 5)
        item5.setTitle("Item 5")

        menu.addMenuItem(1, item1)
        menu.addMenuItem(2, item2)
        menu.addMenuItem(3, item3)
        menu.addMenuItem(4, item4)
        menu.addMenuItem(5, item5)

        val adapter = CustomPopupMenuAdapter(menu, excludedIds = setOf(5), listener = listener)
        // Should exclude the invisible item2 and excluded item5.
        assertThat(adapter.itemCount).isEqualTo(4)
        val items = adapter.getItemsForTesting()
        items[0].apply {
            assertThat(this.item.title).isEqualTo("Item 0")
            assertTrue(this.item.isVisible)
            assertTrue(this.item.isEnabled)
            assertFalse(this.showDivider)
        }
        items[1].apply {
            assertThat(this.item.title).isEqualTo("Item 1")
            assertTrue(this.item.isVisible)
            assertTrue(this.item.isEnabled)
            assertTrue(this.showDivider)
        }
        items[2].apply {
            assertThat(this.item.title).isEqualTo("Item 3")
            assertTrue(this.item.isVisible)
            assertTrue(this.item.isEnabled)
            assertTrue(this.showDivider)
        }
        items[3].apply {
            assertThat(this.item.title).isEqualTo("Item 4")
            assertTrue(this.item.isVisible)
            assertFalse(this.item.isEnabled)
            assertFalse(this.showDivider)
        }
    }

    @Test
    fun testViewHolder() {
        val itemView = spy(View(context))
        val menuContent = spy(View(context))
        val menuTitle = TextView(context)
        val menuShortcut = TextView(context)
        val menuDivider = View(context)
        `when`(itemView.findViewById<View>(R.id.menu_item_content)).thenReturn(menuContent)
        `when`(itemView.findViewById<View>(R.id.menu_item_title)).thenReturn(menuTitle)
        `when`(itemView.findViewById<View>(R.id.menu_item_shortcut)).thenReturn(menuShortcut)
        `when`(itemView.findViewById<View>(R.id.menu_item_divider)).thenReturn(menuDivider)

        val menuItemViewHolder = CustomPopupMenuAdapter.MenuItemViewHolder(itemView)
        // Test menu item 1: enabled and does not show a divider.
        val menuItem1 = TestMenuItem.create(1)
        menuItem1.title = "Item 1"
        menuItem1.isEnabled = true
        menuItem1.setAlphabeticShortcut('a', KeyEvent.META_CTRL_ON)
        val itemData1 = CustomPopupMenuAdapter.MenuItemData(menuItem1, /* showDivider= */ false)
        menuItemViewHolder.bind(itemData1, listener)

        assertEquals(menuTitle.text, "Item 1")
        assertEquals(menuShortcut.text, "Ctrl+A")
        assertTrue(menuTitle.isEnabled)
        assertTrue(menuShortcut.isEnabled)
        assertTrue(menuContent.isEnabled)
        assertFalse(menuDivider.isVisible)
        val contentOnClickCaptor = ArgumentCaptor.forClass(View.OnClickListener::class.java)
        verify(menuContent).setOnClickListener(contentOnClickCaptor.capture())
        contentOnClickCaptor.value.onClick(itemView)
        verify(listener).onItemClick(menuItem1)

        // Clear all invocations before testing the next menu item.
        clearInvocations(menuContent)

        // Test menu item 2: disabled and show a divider.
        val menuItem2 = TestMenuItem.create(1)
        menuItem2.title = "Item 2"
        menuItem2.isEnabled = false
        menuItem2.setAlphabeticShortcut('\b', KeyEvent.META_ALT_ON or KeyEvent.META_SHIFT_ON)
        val itemData2 = CustomPopupMenuAdapter.MenuItemData(menuItem2, /* showDivider= */ true)
        menuItemViewHolder.bind(itemData2, listener)

        assertEquals(menuTitle.text, "Item 2")
        assertEquals(
            menuShortcut.text,
            "Alt+Shift+${context.getString(R.string.keyboard_key_backspace)}",
        )
        assertFalse(menuTitle.isEnabled)
        assertFalse(menuShortcut.isEnabled)
        assertFalse(menuContent.isEnabled)
        assertTrue(menuDivider.isVisible)
        verify(menuContent, never()).setOnClickListener(any())
    }
}
