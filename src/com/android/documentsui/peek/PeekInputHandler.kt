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

import android.view.KeyEvent
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.selection.ItemDetailsLookup.ItemDetails
import androidx.recyclerview.selection.SelectionTracker
import com.android.documentsui.Model
import com.android.documentsui.R
import com.android.documentsui.dirlist.FocusHandler
import com.android.documentsui.dirlist.KeyboardEventListener

/** Handles keyboard events in the scope of Peek. */
class PeekInputHandler(
    private val fm: FragmentManager,
    val model: Model,
    val selectionHelper: SelectionTracker<String>,
    private val focusHandler: FocusHandler,
    var delegate: KeyboardEventListener<ItemDetails<String>>? = null,
) : KeyboardEventListener<ItemDetails<String>>() {

    val isActive: Boolean
        get() {
            val fragment = fm.findFragmentById(R.id.peek_overlay) as? PeekFragment
            return fragment != null && !fragment.isOverlayHidden
        }

    override fun onKey(details: ItemDetails<String>?, keyCode: Int, event: KeyEvent): Boolean {
        val handled = onKeyDown(keyCode, event)
        if (handled) return true
        return delegate?.onKey(details, keyCode, event) ?: false
    }

    /**
     * When Peek in inactive and the RecyclerView has focus on the directory list, the SPACE key
     * event is intercepted so that it is not handled by the default RecyclerView keyboard listener.
     * Once Peek is active (and RecyclerView doesn't have focus), key events are no longer handled
     * at the view level and bubble up to the activity level to handle "hide". Both these cases
     * eventually call this onKeyDown() handler.
     */
    fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) {
            return false
        }

        if (keyCode == KeyEvent.KEYCODE_SPACE) {
            togglePreview()
            return true
        }

        if (!isActive) {
            return false
        }

        when (keyCode) {
            KeyEvent.KEYCODE_ESCAPE -> {
                val fragment = fm.findFragmentById(R.id.peek_overlay) as? PeekFragment
                fragment?.hide()
                focusHandler.focusDirectoryList()
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                navigateToAdjacentDocument(-1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                navigateToAdjacentDocument(1)
                return true
            }
        }

        return false
    }

    private fun togglePreview() {
        if (isActive) {
            val fragment = fm.findFragmentById(R.id.peek_overlay) as? PeekFragment
            fragment!!.hide()
            focusHandler.focusDirectoryList()
        } else {
            val selection = selectionHelper.selection
            // TODO: (b/541953273) - Deal with multi-file selection. Current implementation should
            //  be a no-op if more than a single file is selected.
            if (selection != null && selection.size() == 1) {
                val modelId = selection.firstOrNull()
                if (modelId != null) {
                    val targetDoc = model.getDocument(modelId)
                    if (targetDoc != null) {
                        val fragment = fm.findFragmentById(R.id.peek_overlay) as? PeekFragment
                        if (fragment == null) {
                            // Lazily create the Peek fragment.
                            val newFragment = PeekFragment.create(targetDoc)
                            fm.beginTransaction()
                                .add(R.id.peek_overlay, newFragment)
                                .commitAllowingStateLoss()
                        } else {
                            fragment.show(targetDoc)
                        }
                    }
                }
            }
        }
    }

    private fun navigateToAdjacentDocument(direction: Int) {
        if (!isActive) return
        val selection = selectionHelper.selection
        if (selection == null || selection.size() != 1) return
        val currentModelId = selection.firstOrNull() ?: return
        val modelIds = model.modelIds ?: return

        val currentIndex = modelIds.indexOf(currentModelId)
        if (currentIndex == -1) return

        val targetIndex = currentIndex + direction
        if (targetIndex in modelIds.indices) {
            val targetModelId = modelIds[targetIndex]
            val targetDoc = model.getDocument(targetModelId)
            if (targetDoc != null) {
                selectionHelper.clearSelection()
                selectionHelper.select(targetModelId)
                focusHandler.updateFocusPosition(targetModelId)
                val fragment = fm.findFragmentById(R.id.peek_overlay) as? PeekFragment
                fragment!!.updateDocument(targetDoc)
            }
        }
    }
}
