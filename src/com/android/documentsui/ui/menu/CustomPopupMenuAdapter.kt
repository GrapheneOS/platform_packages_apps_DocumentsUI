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
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.core.view.get
import androidx.core.view.size
import androidx.recyclerview.widget.RecyclerView
import com.android.documentsui.R
import java.util.Locale.getDefault

/** Adapter for [CustomPopupMenu] that displays items from an Android Menu. */
class CustomPopupMenuAdapter
@JvmOverloads
constructor(
    menu: Menu,
    excludedIds: Set<Int> = emptySet(),
    private val listener: OnItemClickListener,
) : RecyclerView.Adapter<CustomPopupMenuAdapter.MenuItemViewHolder>() {

    interface OnItemClickListener {
        fun onItemClick(item: MenuItem)
    }

    private val items = mutableListOf<MenuItemData>()

    data class MenuItemData(val item: MenuItem, val showDivider: Boolean)

    init {
        var lastGroupId = -1
        var isFirst = true
        for (i in 0 until menu.size) {
            val item = menu[i]
            if (item.isVisible && !excludedIds.contains(item.itemId)) {
                val currentGroupId = item.groupId
                // Show divider if the group ID changes between visible items.
                val showDivider = !isFirst && currentGroupId != lastGroupId
                items.add(MenuItemData(item, showDivider))
                lastGroupId = currentGroupId
                isFirst = false
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MenuItemViewHolder {
        val view =
            LayoutInflater.from(parent.context).inflate(R.layout.popup_menu_item, parent, false)
        return MenuItemViewHolder(view)
    }

    override fun onBindViewHolder(holder: MenuItemViewHolder, position: Int) {
        val itemData = items[position]
        holder.bind(itemData, listener)
    }

    override fun getItemCount(): Int = items.size

    @VisibleForTesting
    fun getItemsForTesting(): List<MenuItemData> {
        return items.toList()
    }

    /** The RecyclerView ViewHolder for the single menu item. */
    class MenuItemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val divider: View = itemView.findViewById(R.id.menu_item_divider)
        private val content: View = itemView.findViewById(R.id.menu_item_content)
        private val title: TextView = itemView.findViewById(R.id.menu_item_title)
        private val shortcut: TextView = itemView.findViewById(R.id.menu_item_shortcut)

        fun bind(itemData: MenuItemData, listener: OnItemClickListener) {
            val item = itemData.item
            title.text = item.title
            shortcut.text = extractShortcutString(itemView.context, item)

            divider.visibility = if (itemData.showDivider) View.VISIBLE else View.GONE

            content.isEnabled = item.isEnabled
            title.isEnabled = item.isEnabled
            shortcut.isEnabled = item.isEnabled

            if (item.isEnabled) {
                content.setOnClickListener { listener.onItemClick(item) }
            }
        }

        private fun extractShortcutString(context: Context, item: MenuItem): String {
            val alphaChar = item.alphabeticShortcut
            val alphaModifiers = item.alphabeticModifiers

            if (alphaChar.code != 0) {
                val modifiersString = modifiersToString(alphaModifiers)
                val charString = shortcutCharToString(context, alphaChar)
                return if (modifiersString.isEmpty()) alphaChar.toString()
                else "$modifiersString+$charString"
            }
            return ""
        }

        private fun modifiersToString(modifiers: Int): String {
            val sb = StringBuilder()
            if ((modifiers and KeyEvent.META_ALT_ON) != 0) {
                sb.append("Alt")
            }
            if ((modifiers and KeyEvent.META_CTRL_ON) != 0) {
                if (!sb.isEmpty()) sb.append("+")
                sb.append("Ctrl")
            }
            if ((modifiers and KeyEvent.META_SHIFT_ON) != 0) {
                if (!sb.isEmpty()) sb.append("+")
                sb.append("Shift")
            }
            return sb.toString()
        }

        private fun shortcutCharToString(context: Context, shortcutChar: Char): String {
            return when (shortcutChar) {
                '\n' -> context.getString(R.string.keyboard_key_enter)
                '\b' -> context.getString(R.string.keyboard_key_backspace)
                else -> shortcutChar.toString().uppercase(getDefault())
            }
        }
    }
}
