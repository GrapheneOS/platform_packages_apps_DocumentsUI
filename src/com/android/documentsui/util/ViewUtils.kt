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

package com.android.documentsui.util

import android.view.View

/** Utility methods for view manipulation. */
object ViewUtils {

    /**
     * Shifts padding from a parent view to a child view.
     *
     * This is useful for expanding touch/drag targets of child views to the parent's boundaries
     * while maintaining visual alignment.
     *
     * @param parent The parent view to shift padding from.
     * @param child The child view to shift padding to.
     * @param shiftVertical Whether to shift vertical padding as well.
     * @param keepChildStartPadding Whether to keep the child's original start padding. If false,
     *   the child's start padding will be overwritten by the parent's shifted start padding
     *   (instead of added to it).
     */
    @JvmStatic
    fun shiftPaddingToChild(
        parent: View,
        child: View,
        shiftVertical: Boolean,
        keepChildStartPadding: Boolean,
    ) {
        val ltr = if (parent.layoutDirection == View.LAYOUT_DIRECTION_LTR) 1 else 0
        val rtl = 1 - ltr

        val pL = parent.paddingLeft
        val pT = parent.paddingTop
        val pR = parent.paddingRight
        val pB = parent.paddingBottom

        // Shift horizontal padding.
        // Parent padding start becomes 0, padding end remains.
        parent.setPadding(
            pL * rtl,
            if (shiftVertical) 0 else pT,
            pR * ltr,
            if (shiftVertical) 0 else pB,
        )
        if (shiftVertical) {
            parent.minimumHeight = 0
        }

        val cL = child.paddingLeft
        val cT = child.paddingTop
        val cR = child.paddingRight
        val cB = child.paddingBottom

        var newL = cL + (pL * ltr)
        var newR = cR + (pR * rtl)

        if (!keepChildStartPadding) {
            if (ltr == 1) {
                newL = pL
            } else {
                newR = pR
            }
        }

        child.setPadding(
            newL,
            if (shiftVertical) cT + pT else cT,
            newR,
            if (shiftVertical) cB + pB else cB,
        )
    }
}
