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

package com.android.documentsui.provider

import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.core.os.BundleCompat
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.android.documentsui.base.Providers.AUTHORITY_STORAGE
import com.android.documentsui.base.Providers.HOME_SCREEN_SHORTCUT_TITLE
import com.android.documentsui.base.Providers.ROOT_ID_DEVICE
import com.android.documentsui.services.FileOperationService
import com.android.documentsui.services.Job
import com.android.documentsui.services.JobProgress
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class HomeScreenFileOperationProviderUnitTest {

    private lateinit var provider: HomeScreenFileOperationProvider

    @Before
    fun setUp() {
        provider = HomeScreenFileOperationProvider()
        provider.attachInfo(InstrumentationRegistry.getInstrumentation().targetContext, null)
    }

    @Test
    fun testAddUrisToBundle_maintainsOneToOneMappingWithNulls() {
        val sourceUris =
            arrayListOf(Uri.parse("content://auth/src1"), Uri.parse("content://auth/src2"))
        val destinationUris =
            arrayListOf(Uri.parse("content://auth/dst1"), Uri.parse("content://auth/dst2"))

        val jobProgress =
            JobProgress(
                id = "test-job",
                operationType = FileOperationService.OPERATION_COPY,
                state = Job.STATE_COMPLETED,
                filename = "test.txt",
                numFiles = 2,
                hasFailures = false,
                createdSourceUris = sourceUris,
                createdUris = destinationUris,
            )

        val out = Bundle()
        provider.addUrisToBundle(jobProgress, out)

        val receivedSourceUris =
            BundleCompat.getParcelableArrayList(out, "createdSourceUris", Uri::class.java)
        val receivedDestinationUris =
            BundleCompat.getParcelableArrayList(out, "createdUris", Uri::class.java)

        assertThat(receivedSourceUris).hasSize(2)
        assertThat(receivedDestinationUris).hasSize(2)

        assertThat(receivedSourceUris!![0]).isEqualTo(sourceUris[0])
        assertThat(receivedSourceUris[1]).isEqualTo(sourceUris[1])

        // Since these URIs won't resolve in MediaStore during this unit test, they should be null
        // in the output bundle, but the list size MUST be maintained.
        assertThat(receivedDestinationUris!![0]).isNull()
        assertThat(receivedDestinationUris[1]).isNull()
    }

    @Test(expected = IllegalStateException::class)
    fun testAddUrisToBundle_throwsOnMismatchedSizes() {
        val sourceUris = arrayListOf(Uri.parse("content://auth/src1"))
        val destinationUris = arrayListOf<Uri>() // Mismatched size

        val jobProgress =
            JobProgress(
                id = "test-job",
                operationType = FileOperationService.OPERATION_COPY,
                state = Job.STATE_COMPLETED,
                filename = "test.txt",
                numFiles = 1,
                hasFailures = false,
                createdSourceUris = sourceUris,
                createdUris = destinationUris,
            )

        val out = Bundle()
        provider.addUrisToBundle(jobProgress, out)
    }

    @Test
    fun testMoveDirectoryIntoItself_fails() {
        val docId = "${ROOT_ID_DEVICE}:${HOME_SCREEN_SHORTCUT_TITLE}/test_self_move"
        val testDirUri = DocumentsContract.buildDocumentUri(AUTHORITY_STORAGE, docId)

        val extras =
            Bundle().apply {
                putParcelableArrayList("uris", arrayListOf(testDirUri))
                putString("finalDestination", "test_self_move")
            }
        val result = provider.call("moveToHomeScreen", null, extras)

        assertThat(result?.getBoolean("success")).isFalse()
    }

    @Test
    fun testMoveDirectoryIntoDescendant_fails() {
        val docId = "${ROOT_ID_DEVICE}:${HOME_SCREEN_SHORTCUT_TITLE}/test_descendant_move"
        val testDirUri = DocumentsContract.buildDocumentUri(AUTHORITY_STORAGE, docId)

        val extras =
            Bundle().apply {
                putParcelableArrayList("uris", arrayListOf(testDirUri))
                putString("finalDestination", "test_descendant_move/child")
            }
        val result = provider.call("moveToHomeScreen", null, extras)

        assertThat(result?.getBoolean("success")).isFalse()
    }
}
