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
import android.net.Uri
import android.os.Build
import android.platform.test.annotations.EnableFlags
import android.platform.test.annotations.RequiresFlagsEnabled
import android.platform.test.flag.junit.DeviceFlagsValueProvider
import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.RequiresExtension
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import androidx.media3.ui.PlayerView
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.documentsui.R
import com.android.documentsui.base.DocumentInfo
import com.android.documentsui.flags.Flags.FLAG_USE_MATERIAL3
import com.android.documentsui.flags.Flags.FLAG_USE_PEEK_PREVIEW_RO
import com.android.documentsui.rules.OverrideFlagsRule
import com.android.documentsui.testing.TestEventListener
import com.android.documentsui.util.Material3Config.Companion.getRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.any
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

@SmallTest
@EnableFlags(FLAG_USE_MATERIAL3)
// TODO(b/433858983): Change to EnableFlags once peek is overridable in FlagUtils.
@RequiresFlagsEnabled(FLAG_USE_PEEK_PREVIEW_RO)
@RunWith(AndroidJUnit4::class)
class FileTypeHandlerTest {
    @get:Rule val setFlags = OverrideFlagsRule()

    // TODO(b/433858983): Remove CheckFlagsRule once peek is overridable in FlagUtils.
    @get:Rule val checkFlags = DeviceFlagsValueProvider.createCheckFlagsRule()

    private lateinit var context: Context
    private lateinit var parentFrame: FrameLayout

    @Before
    fun setUp() {
        context =
            ContextThemeWrapper(
                InstrumentationRegistry.getInstrumentation().targetContext,
                getRes(R.style.DocumentsDefaultTheme),
            )
        parentFrame = FrameLayout(context)
    }

    @Test
    @UiThreadTest
    fun testUnsupportedFileTypeHandler_renderAndClear() {
        val handler = UnsupportedFileTypeHandler(parentFrame)
        // Render the "No preview" view
        handler.renderFile(/* doc= */ null)
        assertEquals(1, parentFrame.childCount)
        val view = parentFrame.getChildAt(0)
        assertTrue(view is FrameLayout)

        // Clear Peek.
        handler.clear()
        assertEquals(0, parentFrame.childCount)
    }

    @Test
    @UiThreadTest
    fun testImageTypeHandler_renderAndClear() {
        val docInfo =
            DocumentInfo().apply {
                displayName = "test.jpg"
                mimeType = "image/jpeg"
                derivedUri = Uri.parse("content://com.android.documentsui/document/test")
            }
        val handler = ImageTypeHandler(parentFrame)

        // Render the file
        handler.renderFile(docInfo)
        assertEquals(1, parentFrame.childCount)
        val view = parentFrame.getChildAt(0)
        assertTrue(view is ImageView)

        // Clear Peek
        handler.clear()
        assertEquals(0, parentFrame.childCount)
    }

    @Test
    @UiThreadTest
    fun testAudioAndVideoTypeHandler_renderAndClear() {
        val docInfo =
            DocumentInfo().apply {
                displayName = "test.mp4"
                mimeType = "video/mp4"
                derivedUri = Uri.parse("content://com.android.documentsui/document/test")
            }
        val handler = AudioAndVideoTypeHandler(parentFrame)

        // Render the file
        handler.renderFile(docInfo)
        assertEquals(1, parentFrame.childCount)
        val view = parentFrame.getChildAt(0)
        assertTrue(view is PlayerView)

        // Clear Peek
        handler.clear()
        assertEquals(0, parentFrame.childCount)
    }

    @Test
    @RequiresExtension(extension = Build.VERSION_CODES.S, version = 13)
    fun testPdfTypeHandler_renderAndClear() {
        val docInfo =
            DocumentInfo().apply {
                displayName = "test.pdf"
                mimeType = "application/pdf"
                derivedUri = Uri.parse("content://com.android.documentsui/document/test")
            }
        val mockFm = mock(FragmentManager::class.java)
        val mockFt = mock(FragmentTransaction::class.java)
        `when`(mockFm.beginTransaction()).thenReturn(mockFt)
        `when`(mockFt.replace(anyInt(), any(Fragment::class.java))).thenReturn(mockFt)
        `when`(mockFt.remove(any(Fragment::class.java))).thenReturn(mockFt)

        val handler =
            object : PdfTypeHandler(parentFrame, mockFm) {
                val pdfUri = TestEventListener<Uri?>()

                override fun setPdfUri(uri: Uri?) {
                    pdfUri.accept(uri)
                }
            }

        // Render the file
        handler.renderFile(docInfo)

        // Verify content description is set for accessibility
        assertEquals(
            context.getString(R.string.a11y_peek_pdf_preview, docInfo.displayName),
            parentFrame.contentDescription,
        )

        handler.pdfUri.assertCalled()
        handler.pdfUri.assertLastArgument(docInfo.documentUri)

        // Verify that replace transaction was committed
        verify(mockFt).replace(eq(parentFrame.id), any(Fragment::class.java))
        verify(mockFt).commitNow()

        // Clear Peek
        handler.clear()
        assertEquals(null, parentFrame.contentDescription)

        // Verify fragment removal was committed
        verify(mockFt).remove(any(Fragment::class.java))
        verify(mockFt).commitAllowingStateLoss()
    }
}
