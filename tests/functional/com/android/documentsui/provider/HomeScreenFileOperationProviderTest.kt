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

import android.content.Context
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.DeadObjectException
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Parcel
import android.platform.test.annotations.RequiresFlagsEnabled
import android.platform.test.flag.junit.DeviceFlagsValueProvider
import androidx.core.os.BundleCompat
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.android.documentsui.DocumentsProviderHelper
import com.android.documentsui.StubProvider
import com.android.documentsui.base.DocumentInfo
import com.android.documentsui.base.Providers.ROOT_ID_DEVICE
import com.android.documentsui.base.UserId
import com.android.documentsui.flags.Flags.FLAG_HOMESCREEN_FILE_OPERATIONS_CONTENTPROVIDER
import com.android.documentsui.rules.TestFilesRule
import com.google.common.truth.Truth.assertThat
import java.util.ArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@RequiresFlagsEnabled(FLAG_HOMESCREEN_FILE_OPERATIONS_CONTENTPROVIDER)
class HomeScreenFileOperationProviderTest {

    @get:Rule val testFilesRule = TestFilesRule()
    @get:Rule val checkFlags = DeviceFlagsValueProvider.createCheckFlagsRule()

    private lateinit var context: Context
    private lateinit var provider: HomeScreenFileOperationProvider
    private lateinit var storageHelper: DocumentsProviderHelper
    private var homeScreenFolderUri: Uri? = null

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        provider = HomeScreenFileOperationProvider()
        provider.attachInfo(context, null)

        storageHelper = DocumentsProviderHelper.setupStorageAuthorityDocsHelper(context)
        val storageRoot = storageHelper.getRoot(ROOT_ID_DEVICE)

        val homeScreenDir = storageHelper.findDocument(storageRoot.documentId, "Home screen")
        homeScreenFolderUri =
            homeScreenDir?.derivedUri ?: storageHelper.createFolder(storageRoot, "Home screen")
    }

    @After
    fun tearDown() {
        homeScreenFolderUri?.let { uri ->
            val homeScreenDirInfo =
                DocumentInfo.fromUri(context.contentResolver, uri, UserId.DEFAULT_USER)

            // Cleanup all potential test files
            val prefixes = listOf("test_file", "test_moc_copy_file", "test_moc_move_file")
            for (prefix in prefixes) {
                for (i in 0 until 10) {
                    storageHelper
                        .findDocument(homeScreenDirInfo.documentId, "${prefix}_$i.txt")
                        ?.let { doc -> storageHelper.deleteDocument(doc.derivedUri) }
                }
            }

            storageHelper.findDocument(homeScreenDirInfo.documentId, "subfolder")?.let { doc ->
                storageHelper.deleteDocument(doc.derivedUri)
            }
        }
    }

    @Test
    fun testCopyFilesToHomeScreen() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)

        val testUri = stubProviderHelper.createFolder(rootDir0, "test")
        val numFiles = 5
        val uris = createTestFiles(stubProviderHelper, testUri, "test_file", numFiles)

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }
        val finishData = executeAndAwaitFinish(METHOD_COPY, null, extras)

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)
        for (i in 0 until numFiles) {
            storageHelper.assertHasFile(homeScreenDirInfo.documentId, "test_file_$i.txt")
        }

        val receivedSourceUris = finishData.getCreatedSourceUris()
        val receivedDestinationUris = finishData.getCreatedUris()

        assertThat(receivedSourceUris).hasSize(numFiles)
        assertThat(receivedDestinationUris).hasSize(numFiles)
        for (i in 0 until numFiles) {
            assertThat(receivedSourceUris!![i]).isEqualTo(uris[i])
            assertThat(receivedDestinationUris!![i]).isNotNull()
        }
    }

    @Test
    fun testMoveFilesToHomeScreen() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)

        val testUri = stubProviderHelper.createFolder(rootDir0, "test_move")
        val numFiles = 3
        val uris = createTestFiles(stubProviderHelper, testUri, "test_move_file", numFiles)

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)
        if (storageHelper.findDocument(homeScreenDirInfo.documentId, "subfolder") == null) {
            storageHelper.createFolder(homeScreenFolderUri, "subfolder")
        }

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }
        val finishData = executeAndAwaitFinish(METHOD_MOVE, "subfolder", extras)

        storageHelper.assertHasDirectory(homeScreenDirInfo.documentId, "subfolder")
        val subfolderInfo = storageHelper.findDocument(homeScreenDirInfo.documentId, "subfolder")
        storageHelper.assertChildCount(subfolderInfo!!.documentId, numFiles)
        for (i in 0 until numFiles) {
            storageHelper.assertHasFile(subfolderInfo.documentId, "test_move_file_$i.txt")
        }

        val testDirInfo =
            DocumentInfo.fromUri(context.contentResolver, testUri, UserId.DEFAULT_USER)
        stubProviderHelper.assertChildCount(testDirInfo.documentId, 0)

        assertThat(finishData.getCreatedSourceUris()).hasSize(numFiles)
        assertThat(finishData.getCreatedUris()).hasSize(numFiles)
    }

    @Test
    fun testCallbackDeadObjectException_stopsCollection() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)

        val testUri = stubProviderHelper.createFolder(rootDir0, "test_dead_callback")
        val numFiles = 5
        val uris = createTestFiles(stubProviderHelper, testUri, "test_file_dead", numFiles)

        // Special case: we need a dead binder, so we don't use executeAndAwaitFinish
        var transactCount = 0
        val deadBinder =
            object : Binder() {
                override fun onTransact(
                    code: Int,
                    data: Parcel,
                    reply: Parcel?,
                    flags: Int,
                ): Boolean {
                    transactCount++
                    throw DeadObjectException()
                }
            }

        val extras =
            Bundle().apply {
                putParcelableArrayList(ARG_URIS, uris)
                putParcelable(ARG_CALLBACK, Messenger(deadBinder))
            }

        provider.call(METHOD_COPY, null, extras)

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)

        // Since the callback is dead, we must poll the destination
        var allCopied = false
        for (i in 0 until 30) {
            if (
                storageHelper.findDocument(homeScreenDirInfo.documentId, "test_file_dead_4.txt") !=
                    null
            ) {
                allCopied = true
                break
            }
            Thread.sleep(500)
        }

        assertThat(allCopied).isTrue()
        assertThat(transactCount).isEqualTo(1)
    }

    @Test
    fun testMoveOrCopyToHomeScreen_Copy() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)

        val testUri = stubProviderHelper.createFolder(rootDir0, "test_moc_copy")
        val numFiles = 2
        val uris = createTestFiles(stubProviderHelper, testUri, "test_moc_copy_file", numFiles)

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }
        executeAndAwaitFinish(METHOD_MOVE_OR_COPY, null, extras)

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)
        for (i in 0 until numFiles) {
            storageHelper.assertHasFile(homeScreenDirInfo.documentId, "test_moc_copy_file_$i.txt")
        }

        val testDirInfo =
            DocumentInfo.fromUri(context.contentResolver, testUri, UserId.DEFAULT_USER)
        stubProviderHelper.assertChildCount(testDirInfo.documentId, numFiles)
    }

    @Test
    fun testMoveOrCopyToHomeScreen_Move() {
        val storageRoot = storageHelper.getRoot(ROOT_ID_DEVICE)

        val testUri = storageHelper.createFolder(storageRoot, "test_moc_move")
        val numFiles = 2
        val uris = createTestFiles(storageHelper, testUri, "test_moc_move_file", numFiles)

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }
        executeAndAwaitFinish(METHOD_MOVE_OR_COPY, null, extras)

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)
        for (i in 0 until numFiles) {
            storageHelper.assertHasFile(homeScreenDirInfo.documentId, "test_moc_move_file_$i.txt")
        }

        val testDirInfo =
            DocumentInfo.fromUri(context.contentResolver, testUri, UserId.DEFAULT_USER)
        storageHelper.assertChildCount(testDirInfo.documentId, 0)
    }

    @Test
    fun testMoveOrCopyToHomeScreen_Mixed() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)
        val storageRoot = storageHelper.getRoot(ROOT_ID_DEVICE)

        val testStubUri = stubProviderHelper.createFolder(rootDir0, "test_moc_mixed_stub")
        val testStorageUri = storageHelper.createFolder(storageRoot, "test_moc_mixed_storage")

        val uris =
            ArrayList<Uri>().apply {
                addAll(createTestFiles(stubProviderHelper, testStubUri, "stub", 1))
                addAll(createTestFiles(storageHelper, testStorageUri, "storage", 1))
            }

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }
        executeAndAwaitFinish(METHOD_MOVE_OR_COPY, null, extras)

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)

        storageHelper.assertHasFile(homeScreenDirInfo.documentId, "stub_0.txt")
        storageHelper.assertHasFile(homeScreenDirInfo.documentId, "storage_0.txt")

        // Verify that it was a copy, not a move
        val testStubDirInfo =
            DocumentInfo.fromUri(context.contentResolver, testStubUri, UserId.DEFAULT_USER)
        stubProviderHelper.assertChildCount(testStubDirInfo.documentId, 1)

        val testStorageDirInfo =
            DocumentInfo.fromUri(context.contentResolver, testStorageUri, UserId.DEFAULT_USER)
        storageHelper.assertChildCount(testStorageDirInfo.documentId, 1)
    }

    @Test
    fun testCopyFiles_populatesMappingsOnFinish() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)

        val testUri = stubProviderHelper.createFolder(rootDir0, "test_deferred")
        val numFiles = 10
        val uris = createTestFiles(stubProviderHelper, testUri, "test_file", numFiles)

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }
        val progressLatch = CountDownLatch(1)
        var progressMappingsReceived = false

        val finishData =
            executeAndAwaitFinish(METHOD_COPY, null, extras) { data ->
                if (
                    !data.getCreatedSourceUris().isNullOrEmpty() &&
                        !data.getCreatedUris().isNullOrEmpty()
                ) {
                    progressMappingsReceived = true
                }
                progressLatch.countDown()
            }

        // Wait for at least one progress message
        assertThat(progressLatch.await(10, TimeUnit.SECONDS)).isTrue()
        assertThat(progressMappingsReceived).isFalse()

        assertThat(finishData.getCreatedSourceUris()).hasSize(numFiles)
        assertThat(finishData.getCreatedUris()).hasSize(numFiles)
    }

    @Test
    fun testCopyFiles_mappingsContainMediaStoreUris() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)

        val testUri = stubProviderHelper.createFolder(rootDir0, "test_mediastore")
        val uris = createTestFiles(stubProviderHelper, testUri, "test_file", 1)

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }
        val finishData = executeAndAwaitFinish(METHOD_COPY, null, extras)

        assertThat(finishData.getCreatedSourceUris()!![0]).isEqualTo(uris[0])
        // Destination URI should be a MediaStore URI, not an ExternalStorageProvider URI
        assertThat(finishData.getCreatedUris()!![0].authority).isEqualTo("media")
    }

    private fun createTestFiles(
        helper: DocumentsProviderHelper,
        parent: Uri,
        prefix: String,
        count: Int,
    ): ArrayList<Uri> {
        val uris = ArrayList<Uri>()
        for (i in 0 until count) {
            val name = "${prefix}_$i.txt"
            uris.add(helper.createDocument(parent, "text/plain", name))
        }
        return uris
    }

    private fun executeAndAwaitFinish(
        method: String,
        arg: String?,
        extras: Bundle,
        timeout: Long = 30,
        onProgress: ((Bundle) -> Unit)? = null,
    ): Bundle {
        extras.putString(ARG_FINAL_DESTINATION, arg ?: "")
        val finishLatch = CountDownLatch(1)
        var finishData: Bundle? = null
        val callback =
            Messenger(
                object : Handler(Looper.getMainLooper()) {
                    override fun handleMessage(msg: Message) {
                        when (msg.what) {
                            CB_MSG_PROGRESS -> onProgress?.invoke(msg.data)
                            CB_MSG_FINISH -> {
                                finishData = msg.data
                                finishLatch.countDown()
                            }
                        }
                    }
                }
            )
        extras.putParcelable(ARG_CALLBACK, callback)
        provider.call(method, arg, extras)
        assertThat(finishLatch.await(timeout, TimeUnit.SECONDS)).isTrue()
        return finishData!!
    }

    private fun Bundle.getCreatedSourceUris(): ArrayList<Uri>? =
        BundleCompat.getParcelableArrayList(this, CB_ARG_CREATED_SOURCE_URIS, Uri::class.java)

    private fun Bundle.getCreatedUris(): ArrayList<Uri>? =
        BundleCompat.getParcelableArrayList(this, CB_ARG_CREATED_URIS, Uri::class.java)

    @Test
    fun testCopyFolderToItself_isPrevented() {
        val uris = arrayListOf(homeScreenFolderUri!!)

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        // Attempt to copy the Home Screen directory to the Home Screen directory
        val finishData = executeAndAwaitFinish(METHOD_COPY, null, extras)

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)

        // Verify that a nested "Home screen" directory was not created inside the Home screen
        val nestedHomeScreen =
            storageHelper.findDocument(homeScreenDirInfo.documentId, "Home screen")
        assertThat(nestedHomeScreen).isNull()

        // Verify that the operation reported the URI as failed
        val failedUris = finishData.getFailedUris()
        assertThat(failedUris).contains(homeScreenFolderUri)
    }

    @Test
    fun testCopyFolderToSubdirectory_isPrevented() {
        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)

        // Create a subdirectory inside Home screen
        val subfolderUri = storageHelper.createFolder(homeScreenFolderUri, "subfolder")

        val uris = arrayListOf(homeScreenFolderUri!!)
        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        // Attempt to copy the Home Screen directory to its own subdirectory ("subfolder")
        val finishData = executeAndAwaitFinish(METHOD_COPY, "subfolder", extras)

        // Verify that a nested "Home screen" directory was not created inside the subdirectory
        val subfolderInfo = storageHelper.findDocument(homeScreenDirInfo.documentId, "subfolder")
        val nestedHomeScreen = storageHelper.findDocument(subfolderInfo!!.documentId, "Home screen")
        assertThat(nestedHomeScreen).isNull()

        // Verify that the operation reported the URI as failed
        val failedUris = finishData.getFailedUris()
        assertThat(failedUris).contains(homeScreenFolderUri)
    }

    private fun Bundle.getFailedUris(): ArrayList<Uri>? =
        BundleCompat.getParcelableArrayList(this, CB_ARG_FAILED_URIS, Uri::class.java)

    companion object {
        private const val METHOD_MOVE = "moveToHomeScreen"
        private const val METHOD_COPY = "copyToHomeScreen"
        private const val METHOD_MOVE_OR_COPY = "moveOrCopyToHomeScreen"
        private const val ARG_URIS = "uris"
        private const val ARG_CALLBACK = "callback"
        private const val ARG_FINAL_DESTINATION = "finalDestination"
        private const val RET_SUCCESS = "success"
        private const val CB_ARG_PROGRESS = "progress"
        private const val CB_ARG_CREATED_SOURCE_URIS = "createdSourceUris"
        private const val CB_ARG_CREATED_URIS = "createdUris"
        private const val CB_ARG_FAILED_URIS = "failedUris"
        private const val CB_MSG_PROGRESS = 1
        private const val CB_MSG_FINISH = 2
    }
}
