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

import android.graphics.drawable.Drawable
import android.util.Log
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams
import android.widget.ImageView
import com.android.documentsui.GlideApp
import com.android.documentsui.R
import com.android.documentsui.base.DocumentInfo
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target

/** File type handler for images. */
class ImageTypeHandler(previewFrame: FrameLayout) : FileTypeHandler(previewFrame) {
    companion object {
        private const val TAG = "ImageTypeHandler"
    }

    // Keep a reference to the displayed ImageView, for cleanup purpose.
    private var imageView: ImageView? = null

    private val glideRequestListener =
        object : RequestListener<Drawable> {
            override fun onLoadFailed(
                e: GlideException?,
                model: Any?,
                target: Target<Drawable>,
                isFirstResource: Boolean,
            ): Boolean {
                Log.e(TAG, "Glide image load request failed: ", e)
                // Remove the ImageView from the view hierarchy.
                imageView = null
                previewFrame.removeAllViews()
                // Display default "No preview available" screen.
                onRenderFailed()
                // Return false to indicate the target hasn't been modified by the listener.
                return false
            }

            override fun onResourceReady(
                resource: Drawable,
                model: Any,
                target: Target<Drawable>,
                datasource: DataSource,
                isFirstResource: Boolean,
            ): Boolean {
                // Return false to indicate the target hasn't been modified by the listener.
                return false
            }
        }

    override fun renderFile(doc: DocumentInfo?) {
        if (doc == null) {
            Log.i(TAG, "No document provided to render file for ImageTypeHandler.")
            onRenderFailed()
            return
        }
        imageView =
            ImageView(previewFrame.context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription =
                    context.getString(R.string.a11y_peek_image_preview, doc.displayName)
            }
        previewFrame.addView(imageView)

        GlideApp.with(previewFrame)
            .load(doc.derivedUri)
            .fitCenter()
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .listener(glideRequestListener)
            .into(imageView!!)
    }

    override fun clear() {
        // Cancel any Glide load request if one is in progress.
        imageView?.let {
            GlideApp.with(previewFrame).clear(it)
            imageView = null
        }
        super.clear()
    }
}
