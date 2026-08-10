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

import android.util.Log
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.android.documentsui.base.DocumentInfo
import kotlinx.coroutines.CoroutineScope

/** File type handler for audio and video contents. */
class AudioAndVideoTypeHandler(previewFrame: FrameLayout, coroutineScope: CoroutineScope) :
    FileTypeHandler(previewFrame, coroutineScope) {
    companion object {
        private const val TAG = "AudioVideoTypeHandler"
    }

    var player: ExoPlayer? = null
    private var docInfo: DocumentInfo? = null

    private val playerListener =
        object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "ExoPlayer Error: ${error.message}")
                clear()
                onRenderFailed(docInfo)
            }
        }

    override fun renderFile(doc: DocumentInfo?) {
        if (doc == null) {
            Log.i(TAG, "No document provided to render file for AudioAndVideoTypeHandler.")
            onRenderFailed(null)
            return
        }
        docInfo = doc
        val playerView =
            PlayerView(previewFrame.context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            }
        previewFrame.addView(playerView)

        player = ExoPlayer.Builder(previewFrame.context).build()
        player!!.setMediaItem(MediaItem.fromUri(doc.derivedUri))

        player!!.addListener(playerListener)
        playerView.player = player
        player!!.prepare()
        player!!.playWhenReady = true
    }

    override fun clear() {
        // Stop the player and release its internal resources.
        player?.let {
            it.release()
            player = null
        }
        super.clear()
    }
}
