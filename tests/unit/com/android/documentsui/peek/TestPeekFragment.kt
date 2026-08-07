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

import com.android.documentsui.base.DocumentInfo
import com.android.documentsui.testing.TestEventListener

class TestPeekFragment : PeekFragment() {
    val currentDoc = TestEventListener<DocumentInfo?>()

    override var isOverlayHidden: Boolean = false

    override fun show(doc: DocumentInfo) {
        isOverlayHidden = false
        currentDoc.accept(doc)
    }

    override fun hide() {
        isOverlayHidden = true
        currentDoc.accept(null)
    }

    override fun updateDocument(doc: DocumentInfo) {
        currentDoc.accept(doc)
    }
}
