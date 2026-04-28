/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.documentsui.queries

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.platform.test.annotations.EnableFlags
import android.platform.test.annotations.RequiresFlagsEnabled
import android.platform.test.flag.junit.DeviceFlagsValueProvider
import android.provider.DocumentsContract
import android.provider.Flags.FLAG_ENABLE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API
import android.view.View
import android.widget.LinearLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.documentsui.MetricConsts
import com.android.documentsui.R
import com.android.documentsui.base.DocumentInfo
import com.android.documentsui.base.RootInfo
import com.android.documentsui.base.UserId
import com.android.documentsui.flags.Flags.FLAG_USE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API
import com.android.documentsui.flags.Flags.FLAG_USE_MATERIAL3
import com.android.documentsui.flags.Flags.FLAG_USE_SEARCH_V2_READ_ONLY
import com.android.documentsui.rules.OverrideFlagsRule
import com.android.documentsui.testing.TestMenu
import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.spy

class TestSearchOptionsListener : SearchOptionsListener {
    var optionsState: SearchOptionsState? = null

    override fun onOptionsChanged(options: SearchOptionsState) {
        optionsState = options
    }
}

@EnableFlags(FLAG_USE_SEARCH_V2_READ_ONLY)
@RunWith(AndroidJUnit4::class)
@SmallTest
class SearchOptionsControllerTest {
    @get:Rule val setFlags = OverrideFlagsRule()

    @get:Rule val checkFlags = DeviceFlagsValueProvider.createCheckFlagsRule()

    lateinit var context: Context
    lateinit var controller: SearchOptionsController
    lateinit var container: LinearLayout
    val optionsListener = TestSearchOptionsListener()

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        container = spy(LinearLayout(context))
        controller = SearchOptionsController(container)
        controller.setOptionChangeListener(optionsListener)
    }

    @Test
    fun testOptionsUpdateWorks() {
        for (e in enumValues<SearchLocationOption>()) {
            controller.onLocationSelected(e.value)
            controller.notifyOptionsChangeListener()
            assertEquals(optionsListener.optionsState!!.location, e)
        }
        for (e in enumValues<LastModifiedOption>()) {
            controller.onLastModifiedSelected(e.value)
            controller.notifyOptionsChangeListener()
            assertEquals(optionsListener.optionsState!!.lastModified, e)
        }
        for (e in enumValues<FileTypeOption>()) {
            controller.onFileTypeSelected(e.value)
            controller.notifyOptionsChangeListener()
            assertEquals(optionsListener.optionsState!!.fileType, e)
        }
    }

    @Test
    fun testGetOptionsQueryArgs() {
        // Reset the options to minimum filtering state.
        controller.onLocationSelected(SearchLocationOption.EVERYWHERE.ordinal)
        controller.onLastModifiedSelected(LastModifiedOption.ANY_TIME.ordinal)
        controller.onFileTypeSelected(FileTypeOption.ANY_TYPE.ordinal)

        val queryArgs = controller.getOptionsQueryArgs()
        // Expect no query args with the default (no limits) settings.
        assertEquals(queryArgs.size, 0)
    }

    @Test
    fun testSetSelectedFileType() {
        controller.setSelectedFileType(MetricConsts.TYPE_CHIP_AUDIOS)
        controller.notifyOptionsChangeListener()
        assertEquals(optionsListener.optionsState!!.fileType, FileTypeOption.AUDIO)

        controller.setSelectedFileType(MetricConsts.TYPE_CHIP_VIDEOS)
        controller.notifyOptionsChangeListener()
        assertEquals(optionsListener.optionsState!!.fileType, FileTypeOption.VIDEO)

        controller.setSelectedFileType(MetricConsts.TYPE_CHIP_IMAGES)
        controller.notifyOptionsChangeListener()
        assertEquals(optionsListener.optionsState!!.fileType, FileTypeOption.IMAGES)

        controller.setSelectedFileType(MetricConsts.TYPE_CHIP_DOCS)
        controller.notifyOptionsChangeListener()
        assertEquals(optionsListener.optionsState!!.fileType, FileTypeOption.DOCUMENTS)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testSetSelectedInvalidFileType() {
        controller.setSelectedFileType(MetricConsts.TYPE_CHIP_FROM_THIS_WEEK)
    }

    @Test
    fun testStateSaving() {
        val expectedTypeOption = FileTypeOption.IMAGES
        val expectedLocationOption = SearchLocationOption.EVERYWHERE
        val expectedModifiedOption = LastModifiedOption.LAST_30_DAYS

        val root =
            RootInfo().apply {
                userId = UserId.of(101)
                authority = "root-authority"
                rootId = "root-123"
            }

        controller.setSearchableLocation(root, null)
        controller.onFileTypeSelected(expectedTypeOption.value)
        controller.onLocationSelected(expectedLocationOption.value)
        controller.onLastModifiedSelected(expectedModifiedOption.value)

        val bundle = Bundle()
        controller.saveState(bundle)

        // Change options to different values. When changing root, expect the default location for
        // a new root to be expected. For other values, expect the on..Selected() method to return
        // true, indicating that the value supplied is different than the value set.
        assertThat(controller.onFileTypeSelected(FileTypeOption.AUDIO.value)).isTrue()
        assertThat(controller.onLocationSelected(SearchLocationOption.ROOT_FOLDER.value)).isTrue()
        assertThat(controller.onLastModifiedSelected(LastModifiedOption.LAST_7_DAYS.value)).isTrue()
        assertThat(
                controller.setSearchableLocation(
                    RootInfo().apply {
                        userId = UserId.of(102)
                        authority = "another-root-authority"
                        rootId = "root-456"
                    },
                    null,
                )
            )
            .isEqualTo(SearchLocationOption.ROOT_FOLDER)

        controller.restoreState(bundle)

        val listener =
            object : SearchOptionsListener {
                override fun onOptionsChanged(options: SearchOptionsState) {
                    assertThat(options.fileType).isEqualTo(expectedTypeOption)
                    assertThat(options.location).isEqualTo(expectedLocationOption)
                    assertThat(options.lastModified).isEqualTo(expectedModifiedOption)
                }
            }
        controller.setOptionChangeListener(listener)
        controller.notifyOptionsChangeListener()
        // Setting root back to the current root does not modify the location.
        assertThat(controller.setSearchableLocation(root, null))
            .isEqualTo(SearchLocationOption.EVERYWHERE)

        // However, if we set to a different root, the location goes back to ROOT_FOLDER.
        assertThat(
                controller.setSearchableLocation(
                    RootInfo().apply {
                        userId = UserId.of(102)
                        authority = "some-other-authority"
                        rootId = "root-789"
                    },
                    null,
                )
            )
            .isEqualTo(SearchLocationOption.ROOT_FOLDER)
    }

    @Test
    fun testLastModifiedAccuracy() {
        controller.onLastModifiedSelected(LastModifiedOption.LAST_DAY.value)
        val queryArgs = controller.getOptionsQueryArgs()
        val threshold = queryArgs.getLong(DocumentsContract.QUERY_ARG_LAST_MODIFIED_AFTER)

        val zone = ZoneId.systemDefault()
        val expected = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()

        assertThat(threshold).isEqualTo(expected)
    }

    @Test
    fun testAllLastModifiedOptions() {
        val zone = ZoneId.systemDefault()
        val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()

        for (option in enumValues<LastModifiedOption>()) {
            if (option == LastModifiedOption.ANY_TIME) continue

            controller.onLastModifiedSelected(option.value)
            val queryArgs = controller.getOptionsQueryArgs()
            val threshold = queryArgs.getLong(DocumentsContract.QUERY_ARG_LAST_MODIFIED_AFTER)

            val expectedOffset = option.millis - (24 * 3600 * 1000L)
            val expectedThreshold = todayStart - expectedOffset

            assertThat(threshold).isEqualTo(expectedThreshold)
        }
    }

    @Test
    @EnableFlags(
        FLAG_USE_SEARCH_V2_READ_ONLY,
        FLAG_USE_MATERIAL3,
        FLAG_USE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API,
    )
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.CINNAMON_BUN, codeName = "C")
    @RequiresFlagsEnabled(FLAG_ENABLE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API)
    fun testSetSearchableLocation_defaultsToThisFolder() {
        val root =
            RootInfo().apply {
                authority = "root-authority"
                rootId = "root-123"
            }
        val folder =
            DocumentInfo().apply {
                authority = "root-authority"
                documentId = "folder-123"
                flags = DocumentInfo.FLAG_SUPPORTS_SUBTREE_SEARCH
            }

        val location = controller.setSearchableLocation(root, folder)

        assertEquals(SearchLocationOption.THIS_FOLDER, location)
    }

    @Test
    @EnableFlags(
        FLAG_USE_SEARCH_V2_READ_ONLY,
        FLAG_USE_MATERIAL3,
        FLAG_USE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API,
    )
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.CINNAMON_BUN, codeName = "C")
    @RequiresFlagsEnabled(FLAG_ENABLE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API)
    fun testSetSearchableLocation_defaultsToRootFolder_whenNoSubtreeSearchSupport() {
        val root =
            RootInfo().apply {
                authority = "root-authority"
                rootId = "root-123"
            }
        val folder =
            DocumentInfo().apply {
                authority = "root-authority"
                documentId = "folder-123"
                flags = 0 // No search support
            }

        val location = controller.setSearchableLocation(root, folder)

        assertEquals(SearchLocationOption.ROOT_FOLDER, location)
    }

    @Test
    @EnableFlags(
        FLAG_USE_SEARCH_V2_READ_ONLY,
        FLAG_USE_MATERIAL3,
        FLAG_USE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API,
    )
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.CINNAMON_BUN, codeName = "C")
    @RequiresFlagsEnabled(FLAG_ENABLE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API)
    fun testUpdateMenu_hidesThisFolder_whenAtRoot() {
        val root =
            RootInfo().apply {
                authority = "root-authority"
                rootId = "root-123"
                documentId = "doc-root"
            }
        val folder =
            DocumentInfo().apply {
                authority = "root-authority"
                documentId = "doc-root"
                flags = DocumentInfo.FLAG_SUPPORTS_SUBTREE_SEARCH
            }

        controller.setSearchableLocation(root, folder)

        val menu = TestMenu.create(R.id.root_folder_option, R.id.this_folder_option)
        controller.updateMenu(menu, SearchLocationOption.ROOT_FOLDER.value, context)

        val thisFolderItem = menu.findItem(R.id.this_folder_option)
        assertEquals(false, thisFolderItem.isVisible)
    }

    @Test
    @EnableFlags(
        FLAG_USE_SEARCH_V2_READ_ONLY,
        FLAG_USE_MATERIAL3,
        FLAG_USE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API,
    )
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.CINNAMON_BUN, codeName = "C")
    @RequiresFlagsEnabled(FLAG_ENABLE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API)
    fun testUpdateMenu_showsThisFolder_whenInSubfolder() {
        val root =
            RootInfo().apply {
                authority = "root-authority"
                rootId = "root-123"
                documentId = "doc-root"
            }
        val folder =
            DocumentInfo().apply {
                authority = "root-authority"
                documentId = "folder-456"
                flags = DocumentInfo.FLAG_SUPPORTS_SUBTREE_SEARCH
            }

        controller.setSearchableLocation(root, folder)

        val menu = TestMenu.create(R.id.root_folder_option, R.id.this_folder_option)
        controller.updateMenu(menu, SearchLocationOption.THIS_FOLDER.value, context)

        val thisFolderItem = menu.findItem(R.id.this_folder_option)
        assertEquals(true, thisFolderItem.isVisible)
    }

    @Test
    @EnableFlags(
        FLAG_USE_SEARCH_V2_READ_ONLY,
        FLAG_USE_MATERIAL3,
        FLAG_USE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API,
    )
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.CINNAMON_BUN, codeName = "C")
    @RequiresFlagsEnabled(FLAG_ENABLE_DOCUMENTSPROVIDER_SEARCH_BY_DOCUMENT_API)
    fun testSetSearchableLocation_recalculatesLocationWhenNotVisible() {
        val root =
            RootInfo().apply {
                authority = "root-authority"
                rootId = "root-123"
            }
        val folder =
            DocumentInfo().apply {
                authority = "root-authority"
                documentId = "folder-123"
                flags = DocumentInfo.FLAG_SUPPORTS_SUBTREE_SEARCH
            }

        var location = controller.setSearchableLocation(root, folder)
        assertEquals(SearchLocationOption.THIS_FOLDER, location)

        doReturn(true).`when`(container).isShown
        doReturn(View.VISIBLE).`when`(container).visibility
        controller.onLocationSelected(SearchLocationOption.EVERYWHERE.value)

        controller.hide()
        doReturn(View.GONE).`when`(container).visibility

        val newRoot =
            RootInfo().apply {
                authority = "root-authority"
                rootId = "root-123"
            }
        val newFolder =
            DocumentInfo().apply {
                authority = "root-authority"
                documentId = "folder-123"
                flags = DocumentInfo.FLAG_SUPPORTS_SUBTREE_SEARCH
            }
        location = controller.setSearchableLocation(newRoot, newFolder)

        assertEquals(SearchLocationOption.THIS_FOLDER, location)
    }
}
