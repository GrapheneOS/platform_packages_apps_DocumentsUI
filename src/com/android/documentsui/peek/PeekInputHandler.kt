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

import android.view.FocusFinder
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.selection.ItemDetailsLookup.ItemDetails
import androidx.recyclerview.selection.SelectionTracker
import com.android.documentsui.Model
import com.android.documentsui.dirlist.FocusHandler
import com.android.documentsui.dirlist.KeyboardEventListener

/** Handles keyboard events in the scope of Peek. */
class PeekInputHandler(
    private val peekController: PeekController,
    val model: Model,
    val selectionHelper: SelectionTracker<String>,
    private val focusHandler: FocusHandler,
    var delegate: KeyboardEventListener<ItemDetails<String>>? = null,
) : KeyboardEventListener<ItemDetails<String>>() {

    private var handledEscape = false

    val isActive: Boolean
        get() = peekController.isPeekActive

    override fun onKey(details: ItemDetails<String>?, keyCode: Int, event: KeyEvent): Boolean {
        val handled = onKeyDown(keyCode, event)
        if (handled) return true
        return delegate?.onKey(details, keyCode, event) ?: false
    }

    /**
     * Dispatches key events for Peek. Intercepts key events such as ESCAPE and TAB before they
     * reach the activity or window hierarchy.
     */
    fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (isActive) {
                    peekController.hide()
                    // Track that Peek handled the ESCAPE key press so we can also consume the
                    // subsequent ACTION_UP event even after Peek becomes inactive.
                    handledEscape = true
                    return true
                }
            } else if (event.action == KeyEvent.ACTION_UP) {
                if (handledEscape) {
                    // Consume the key release for ESCAPE to prevent it from bubbling up to parent
                    // activities (e.g. PickActivity) and prematurely finishing the app.
                    handledEscape = false
                    return true
                }
            }
            return false
        }

        if (!isActive) {
            return false
        }

        if (event.action == KeyEvent.ACTION_DOWN) {
            return onKeyDown(event.keyCode, event)
        }

        return false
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

        if (keyCode == KeyEvent.KEYCODE_SPACE && event.hasNoModifiers()) {
            togglePreview()
            return true
        }

        if (!isActive) {
            return false
        }

        when (keyCode) {
            KeyEvent.KEYCODE_TAB -> {
                return onTab(event)
            }
            KeyEvent.KEYCODE_ESCAPE -> {
                peekController.hide()
                handledEscape = true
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
            peekController.hide()
        } else {
            val selection = selectionHelper.selection
            // TODO: (b/541953273) - Deal with multi-file selection. Current implementation should
            //  be a no-op if more than a single file is selected.
            if (selection != null && selection.size() == 1) {
                val modelId = selection.firstOrNull()
                if (modelId != null) {
                    val targetDoc = model.getDocument(modelId)
                    if (targetDoc != null) {
                        peekController.peekDocument(targetDoc)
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
                peekController.updateDocument(targetDoc)
            }
        }
    }

    private fun onTab(event: KeyEvent): Boolean {
        val container = peekController.peekContainer as? ViewGroup ?: return false
        val focusedView = container.findFocus()
        val direction = if (event.isShiftPressed) View.FOCUS_BACKWARD else View.FOCUS_FORWARD

        if (focusedView == null) {
            // No view inside Peek is currently focused; focus the first/last focusable element.
            val target = FocusFinder.getInstance().findNextFocus(container, null, direction)
            if (target != null) {
                target.requestFocus()
                return true
            }
        } else {
            // Find the next focusable view, wrapping around to cycle focus when reaching the
            // boundary.
            val nextFocus =
                FocusFinder.getInstance().findNextFocus(container, focusedView, direction)
                    ?: FocusFinder.getInstance().findNextFocus(container, null, direction)
            if (nextFocus != null) {
                nextFocus.requestFocus()
                return true
            }
        }
        return false
    }
}
