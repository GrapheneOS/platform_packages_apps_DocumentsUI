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

import android.content.Context
import android.util.Log
import android.util.Size
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams
import android.widget.ImageView
import com.android.documentsui.R
import com.android.documentsui.base.DocumentInfo
import com.android.documentsui.util.Material3Config.Companion.getRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Abstract class for file rendering in the provided frame. */
abstract class FileTypeHandler(
    protected val previewFrame: FrameLayout,
    protected val coroutineScope: CoroutineScope,
) {
    companion object {
        private const val TAG = "FileTypeHandler"
        private const val THUMBNAIL_MAX_SIDE_PX = 1024
    }

    private var thumbnailJob: Job? = null

    abstract fun renderFile(doc: DocumentInfo?)

    open fun getExtraMetadataTitle(context: Context): String? = null

    open fun clear() {
        thumbnailJob?.cancel()
        thumbnailJob = null
        previewFrame.removeAllViews()
    }

    protected open fun onRenderFailed(doc: DocumentInfo?) {
        if (doc != null && doc.isThumbnailSupported) {
            loadThumbnailFallback(doc)
        } else {
            inflateNoPreview()
        }
    }

    private fun loadThumbnailFallback(doc: DocumentInfo) {
        thumbnailJob?.cancel()
        thumbnailJob = coroutineScope.launch {
            val size = Size(THUMBNAIL_MAX_SIDE_PX, THUMBNAIL_MAX_SIDE_PX)
            val bitmap =
                withContext(Dispatchers.IO) {
                    try {
                        previewFrame.context.contentResolver.loadThumbnail(
                            doc.derivedUri!!,
                            size,
                            null,
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to load thumbnail", e)
                        null
                    }
                }
            if (bitmap != null) {
                // Use ImageView to load the thumbnail of the document.
                val view =
                    ImageView(previewFrame.context).apply {
                        layoutParams =
                            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        contentDescription =
                            context.getString(R.string.a11y_peek_image_preview, doc.displayName)
                        setImageBitmap(bitmap)
                    }
                previewFrame.addView(view)
            } else {
                inflateNoPreview()
            }
        }
    }

    private fun inflateNoPreview() {
        LayoutInflater.from(previewFrame.context)
            .inflate(getRes(R.layout.peek_no_preview), /* root= */ previewFrame)
    }
}
