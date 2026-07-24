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

import android.view.LayoutInflater
import android.widget.FrameLayout
import com.android.documentsui.R
import com.android.documentsui.base.DocumentInfo
import com.android.documentsui.util.Material3Config.Companion.getRes

/** Abstract class for file rendering in the provided frame. */
abstract class FileTypeHandler(protected val previewFrame: FrameLayout) {
    abstract fun renderFile(doc: DocumentInfo?)

    open fun clear() {
        previewFrame.removeAllViews()
    }

    @Suppress("ktlint:standard:comment-wrapping")
    protected fun onRenderFailed() {
        LayoutInflater.from(previewFrame.context)
            .inflate(getRes(R.layout.peek_no_preview), /* root= */ previewFrame)
    }
}
