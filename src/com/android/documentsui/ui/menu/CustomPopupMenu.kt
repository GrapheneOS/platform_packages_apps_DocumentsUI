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
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.documentsui.R

/**
 * A custom popup menu that uses a RecyclerView to display menu items. This allows for precise
 * control over menu item height and overall styling. The item ids in [excludedIds] will not show
 * from the [menu].
 */
class CustomPopupMenu
@JvmOverloads
constructor(
    private val context: Context,
    menu: Menu,
    private val anchor: View,
    excludedIds: Set<Int> = emptySet(),
) {

    private var popupWindow: PopupWindow? = null
    private var menuItemClickListener: MenuItem.OnMenuItemClickListener? = null
    private val contentView: View =
        LayoutInflater.from(context).inflate(R.layout.popup_menu_container, /* root= */ null)
    private val adapter: CustomPopupMenuAdapter

    init {
        val recyclerView = contentView.findViewById<RecyclerView>(R.id.menu_recycler_view)
        recyclerView.layoutManager = LinearLayoutManager(context)

        adapter =
            CustomPopupMenuAdapter(
                menu,
                excludedIds,
                object : CustomPopupMenuAdapter.OnItemClickListener {
                    override fun onItemClick(item: MenuItem) {
                        // Menu items added from the [ApprovedDocMenuController] has item level
                        // handler bound, we will try to execute that first, if there's nothing
                        // bound (returning false), then we run our own onMenuItemClick handler.
                        if (!menu.performIdentifierAction(item.itemId, 0)) {
                            menuItemClickListener?.onMenuItemClick(item)
                        }
                        dismiss()
                    }
                },
            )
        recyclerView.adapter = adapter

        popupWindow =
            PopupWindow(
                    contentView,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    true,
                )
                .apply {
                    elevation = context.resources.getDimension(R.dimen.menu_container_elevation)
                    val background = context.getDrawable(R.drawable.popup_menu_container_background)
                    setBackgroundDrawable(background)
                    isOutsideTouchable = true
                    // Default to true so context menus can overlap the click position.
                    overlapAnchor = true
                    setOnDismissListener { popupWindow = null }
                }

        // Dismiss the popup window when the anchor view is detached from the window, e.g. when the
        // popup window shows and the window size changes (which destroy the old anchor), we want to
        // dismiss the window.
        anchor.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}

                override fun onViewDetachedFromWindow(v: View) {
                    dismiss()
                }
            }
        )
    }

    fun setOverlapAnchor(overlap: Boolean) {
        popupWindow?.overlapAnchor = overlap
    }

    fun setOnMenuItemClickListener(listener: MenuItem.OnMenuItemClickListener?) {
        menuItemClickListener = listener
    }

    /** Show overflow menu popup window at the [anchor] view. */
    fun showOverflowMenu() {
        // ListAdapter submit list asynchronously, need to measure content after update commits.
        adapter.populateMenuItems {
            measureContent()
            // Given the 3-dot menu is so close to the window edge, we always enforce Gravity.END to
            // make sure the popup window's right side aligns with the trigger button's right side,
            // so that the popup window's right side won't be overlap with the app window.
            popupWindow?.showAsDropDown(anchor, 0, 0, Gravity.END)
        }
    }

    /**
     * Show context menu popup window at the [anchor] view with the offset [x] and [y], the offset
     * is relative to the [anchor] view.
     */
    fun showContextMenu(x: Int, y: Int) {
        // ListAdapter submit list asynchronously, need to measure content after update commits.
        adapter.populateMenuItems {
            measureContent()
            // showAsDropDown automatically handles screen boundaries and flipping (e.g., popping up
            // if at the bottom).
            popupWindow?.showAsDropDown(anchor, x, y)
        }
    }

    private fun measureContent() {
        contentView.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        popupWindow?.width = contentView.measuredWidth
        popupWindow?.height = contentView.measuredHeight
    }

    fun updateMenu() {
        popupWindow?.let { window ->
            adapter.populateMenuItems {
                if (window.isShowing) {
                    // The newly added item will cause recycler view height change, we need to
                    // re-calculate its size and update the window size and position (by passing
                    // `anchor`) accordingly.
                    measureContent()
                    window.update(anchor, contentView.measuredWidth, contentView.measuredHeight)
                }
            }
        }
    }

    fun dismiss() {
        popupWindow?.dismiss()
    }

    @VisibleForTesting
    fun getPopupWindow(): PopupWindow? {
        return popupWindow
    }

    @VisibleForTesting
    fun setPopupWindowForTesting(popup: PopupWindow) {
        popupWindow = popup
    }
}
