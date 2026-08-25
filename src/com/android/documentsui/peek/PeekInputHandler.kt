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
import androidx.recyclerview.widget.RecyclerView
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
    private var lastNavigatedIndex: Int = RecyclerView.NO_POSITION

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
            if (selection.size() == 1) {
                val modelId = selection.firstOrNull()
                if (modelId != null) {
                    val targetDoc = model.getDocument(modelId)
                    if (targetDoc != null) {
                        val modelIds = model.modelIds
                        if (modelIds != null) {
                            lastNavigatedIndex = modelIds.indexOf(modelId)
                        }
                        peekController.peekDocument(targetDoc)
                    }
                }
            }
        }
    }

    /**
     * Navigates to preview the adjacent document in the directory list based on the direction. If
     * there is no current selection for the currently previewed file (due to changes in an external
     * window), then it should still select and preview the adjacent file in the specified direction
     * from the most recently previewed file.
     *
     * If changes have been made in an external window and all files have been deleted from the
     * current directory list and Peek preview is currently active, then toggle Peek preview off.
     */
    private fun navigateToAdjacentDocument(direction: Int) {
        if (!isActive) return
        val modelIds = model.modelIds ?: return
        // Toggle Peek preview off if there is no files to view in the directory list.
        if (modelIds.isEmpty()) return togglePreview()

        val selection = selectionHelper.selection
        val currentModelId =
            if (selection.size() == 1) {
                selection.firstOrNull()
            } else {
                null
            }

        val currentIndex =
            if (currentModelId != null) {
                modelIds.indexOf(currentModelId)
            } else {
                RecyclerView.NO_POSITION
            }

        val targetIndex =
            if (currentIndex != RecyclerView.NO_POSITION) {
                currentIndex + direction
            } else {
                val baseIndex =
                    if (lastNavigatedIndex != RecyclerView.NO_POSITION) {
                        lastNavigatedIndex
                    } else if (focusHandler.focusedPosition != RecyclerView.NO_POSITION) {
                        focusHandler.focusedPosition
                    } else {
                        0
                    }

                if (direction > 0) {
                    baseIndex.coerceIn(0, modelIds.lastIndex)
                } else {
                    (baseIndex - 1).coerceIn(0, modelIds.lastIndex)
                }
            }

        if (targetIndex in modelIds.indices) {
            val targetModelId = modelIds[targetIndex]
            val targetDoc = model.getDocument(targetModelId)
            if (targetDoc != null) {
                selectionHelper.clearSelection()
                selectionHelper.select(targetModelId)
                focusHandler.updateFocusPosition(targetModelId)
                peekController.updateDocument(targetDoc)
                lastNavigatedIndex = targetIndex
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
