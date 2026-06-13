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
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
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

            for (i in 0 until 10) {
                storageHelper.findDocument(homeScreenDirInfo.documentId, "test_file_$i.txt")?.let {
                    doc ->
                    storageHelper.deleteDocument(doc.derivedUri)
                }
            }

            storageHelper.findDocument(homeScreenDirInfo.documentId, "subfolder")?.let { doc ->
                storageHelper.deleteDocument(doc.derivedUri)
            }

            for (i in 0 until 2) {
                storageHelper
                    .findDocument(homeScreenDirInfo.documentId, "test_moc_copy_file_$i.txt")
                    ?.let { doc -> storageHelper.deleteDocument(doc.derivedUri) }
            }

            for (i in 0 until 2) {
                storageHelper
                    .findDocument(homeScreenDirInfo.documentId, "test_moc_move_file_$i.txt")
                    ?.let { doc -> storageHelper.deleteDocument(doc.derivedUri) }
            }
        }
    }

    @Test
    fun testCopyFilesToHomeScreen() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)

        val testUri = stubProviderHelper.createFolder(rootDir0, "test")
        val uris = ArrayList<Uri>()
        val numFiles = 5
        for (i in 0 until numFiles) {
            val name = "test_file_$i.txt"
            uris.add(stubProviderHelper.createDocument(testUri, "text/plain", name))
        }

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        var receivedSourceUris: ArrayList<Uri>? = null
        var receivedDestinationUris: ArrayList<Uri>? = null
        val finishLatch = CountDownLatch(1)
        val callback =
            Messenger(
                object : Handler(Looper.getMainLooper()) {
                    override fun handleMessage(msg: Message) {
                        if (msg.what == CB_MSG_FINISH) {
                            val data = msg.data
                            receivedSourceUris =
                                BundleCompat.getParcelableArrayList(
                                    data,
                                    CB_ARG_CREATED_SOURCE_URIS,
                                    Uri::class.java,
                                )
                            receivedDestinationUris =
                                BundleCompat.getParcelableArrayList(
                                    data,
                                    CB_ARG_CREATED_URIS,
                                    Uri::class.java,
                                )
                            finishLatch.countDown()
                        }
                    }
                }
            )
        extras.putParcelable(ARG_CALLBACK, callback)

        provider.call(METHOD_COPY, null, extras)

        val finished = finishLatch.await(30, TimeUnit.SECONDS)
        assertThat(finished).isTrue()

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)
        for (i in 0 until numFiles) {
            storageHelper.assertHasFile(homeScreenDirInfo.documentId, "test_file_$i.txt")
        }

        assertThat(receivedSourceUris).isNotNull()
        assertThat(receivedDestinationUris).isNotNull()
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
        val uris = ArrayList<Uri>()
        val numFiles = 3
        for (i in 0 until numFiles) {
            val name = "test_move_file_$i.txt"
            uris.add(stubProviderHelper.createDocument(testUri, "text/plain", name))
        }

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)
        if (storageHelper.findDocument(homeScreenDirInfo.documentId, "subfolder") == null) {
            storageHelper.createFolder(homeScreenFolderUri, "subfolder")
        }

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        var receivedSourceUris: ArrayList<Uri>? = null
        var receivedDestinationUris: ArrayList<Uri>? = null
        val finishLatch = CountDownLatch(1)
        val callback =
            Messenger(
                object : Handler(Looper.getMainLooper()) {
                    override fun handleMessage(msg: Message) {
                        if (msg.what == CB_MSG_FINISH) {
                            val data = msg.data
                            receivedSourceUris =
                                BundleCompat.getParcelableArrayList(
                                    data,
                                    CB_ARG_CREATED_SOURCE_URIS,
                                    Uri::class.java,
                                )
                            receivedDestinationUris =
                                BundleCompat.getParcelableArrayList(
                                    data,
                                    CB_ARG_CREATED_URIS,
                                    Uri::class.java,
                                )
                            finishLatch.countDown()
                        }
                    }
                }
            )
        extras.putParcelable(ARG_CALLBACK, callback)

        provider.call(METHOD_MOVE, "subfolder", extras)

        val finished = finishLatch.await(30, TimeUnit.SECONDS)
        assertThat(finished).isTrue()

        storageHelper.assertHasDirectory(homeScreenDirInfo.documentId, "subfolder")
        val subfolderInfo = storageHelper.findDocument(homeScreenDirInfo.documentId, "subfolder")
        storageHelper.assertChildCount(subfolderInfo!!.documentId, numFiles)
        for (i in 0 until numFiles) {
            storageHelper.assertHasFile(subfolderInfo.documentId, "test_move_file_$i.txt")
        }

        val testDirInfo =
            DocumentInfo.fromUri(context.contentResolver, testUri, UserId.DEFAULT_USER)
        stubProviderHelper.assertChildCount(testDirInfo.documentId, 0)

        assertThat(receivedSourceUris).isNotNull()
        assertThat(receivedDestinationUris).isNotNull()
        assertThat(receivedSourceUris).hasSize(numFiles)
        assertThat(receivedDestinationUris).hasSize(numFiles)
        for (i in 0 until numFiles) {
            assertThat(receivedSourceUris!![i]).isEqualTo(uris[i])
            assertThat(receivedDestinationUris!![i]).isNotNull()
        }
    }

    @Test
    fun testCallbackDeadObjectException_stopsCollection() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)

        val testUri = stubProviderHelper.createFolder(rootDir0, "test_dead_callback")
        val uris = ArrayList<Uri>()
        val numFiles = 5
        for (i in 0 until numFiles) {
            val name = "test_file_$i.txt"
            uris.add(stubProviderHelper.createDocument(testUri, "text/plain", name))
        }

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        var transactCount = 0
        // Create a Binder that simulates a dead receiver
        val deadBinder =
            object : android.os.Binder() {
                override fun onTransact(
                    code: Int,
                    data: android.os.Parcel,
                    reply: android.os.Parcel?,
                    flags: Int,
                ): Boolean {
                    transactCount++
                    throw android.os.DeadObjectException()
                }
            }

        val callback = Messenger(deadBinder)
        extras.putParcelable(ARG_CALLBACK, callback)

        // Trigger the copy
        provider.call(METHOD_COPY, null, extras)

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)

        // Since the callback is dead, we won't receive the CB_MSG_FINISH message.
        // We must poll the destination to wait for the background copy to finish.
        var allCopied = false
        for (i in 0 until 30) {
            // Check if the last file was copied
            if (
                storageHelper.findDocument(homeScreenDirInfo.documentId, "test_file_4.txt") != null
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
        val uris = ArrayList<Uri>()
        val numFiles = 2
        for (i in 0 until numFiles) {
            val name = "test_moc_copy_file_$i.txt"
            uris.add(stubProviderHelper.createDocument(testUri, "text/plain", name))
        }

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        val finishLatch = CountDownLatch(1)
        val callback =
            Messenger(
                object : Handler(Looper.getMainLooper()) {
                    override fun handleMessage(msg: Message) {
                        if (msg.what == CB_MSG_FINISH) {
                            finishLatch.countDown()
                        }
                    }
                }
            )
        extras.putParcelable(ARG_CALLBACK, callback)

        provider.call(METHOD_MOVE_OR_COPY, null, extras)

        val finished = finishLatch.await(30, TimeUnit.SECONDS)
        assertThat(finished).isTrue()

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
        val uris = ArrayList<Uri>()
        val numFiles = 2
        for (i in 0 until numFiles) {
            val name = "test_moc_move_file_$i.txt"
            uris.add(storageHelper.createDocument(testUri, "text/plain", name))
        }

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        val finishLatch = CountDownLatch(1)
        val callback =
            Messenger(
                object : Handler(Looper.getMainLooper()) {
                    override fun handleMessage(msg: Message) {
                        if (msg.what == CB_MSG_FINISH) {
                            finishLatch.countDown()
                        }
                    }
                }
            )
        extras.putParcelable(ARG_CALLBACK, callback)

        provider.call(METHOD_MOVE_OR_COPY, null, extras)

        val finished = finishLatch.await(30, TimeUnit.SECONDS)
        assertThat(finished).isTrue()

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
                add(stubProviderHelper.createDocument(testStubUri, "text/plain", "stub.txt"))
                add(storageHelper.createDocument(testStorageUri, "text/plain", "storage.txt"))
            }

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        val finishLatch = CountDownLatch(1)
        val callback =
            Messenger(
                object : Handler(Looper.getMainLooper()) {
                    override fun handleMessage(msg: Message) {
                        if (msg.what == CB_MSG_FINISH) {
                            finishLatch.countDown()
                        }
                    }
                }
            )
        extras.putParcelable(ARG_CALLBACK, callback)

        provider.call(METHOD_MOVE_OR_COPY, null, extras)

        val finished = finishLatch.await(30, TimeUnit.SECONDS)
        assertThat(finished).isTrue()

        val homeScreenDirInfo =
            DocumentInfo.fromUri(context.contentResolver, homeScreenFolderUri, UserId.DEFAULT_USER)

        storageHelper.assertHasFile(homeScreenDirInfo.documentId, "stub.txt")
        storageHelper.assertHasFile(homeScreenDirInfo.documentId, "storage.txt")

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
        val uris = ArrayList<Uri>()
        val numFiles = 10
        for (i in 0 until numFiles) {
            val name = "test_file_$i.txt"
            uris.add(stubProviderHelper.createDocument(testUri, "text/plain", name))
        }

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        var progressMappingsReceived = false
        var finishSourceMappings: ArrayList<Uri>? = null
        var finishDestinationMappings: ArrayList<Uri>? = null
        val progressLatch = CountDownLatch(1)
        val finishLatch = CountDownLatch(1)

        val callback =
            Messenger(
                object : Handler(Looper.getMainLooper()) {
                    override fun handleMessage(msg: Message) {
                        val data = msg.data
                        when (msg.what) {
                            CB_MSG_PROGRESS -> {
                                val sourceMappings =
                                    BundleCompat.getParcelableArrayList(
                                        data,
                                        CB_ARG_CREATED_SOURCE_URIS,
                                        Uri::class.java,
                                    )
                                val destinationMappings =
                                    BundleCompat.getParcelableArrayList(
                                        data,
                                        CB_ARG_CREATED_URIS,
                                        Uri::class.java,
                                    )
                                if (
                                    sourceMappings?.isNotEmpty() == true &&
                                        destinationMappings?.isNotEmpty() == true
                                ) {
                                    progressMappingsReceived = true
                                }
                                progressLatch.countDown()
                            }
                            CB_MSG_FINISH -> {
                                finishSourceMappings =
                                    BundleCompat.getParcelableArrayList(
                                        data,
                                        CB_ARG_CREATED_SOURCE_URIS,
                                        Uri::class.java,
                                    )
                                finishDestinationMappings =
                                    BundleCompat.getParcelableArrayList(
                                        data,
                                        CB_ARG_CREATED_URIS,
                                        Uri::class.java,
                                    )
                                finishLatch.countDown()
                            }
                        }
                    }
                }
            )
        extras.putParcelable(ARG_CALLBACK, callback)

        provider.call(METHOD_COPY, null, extras)

        // Wait for at least one progress message
        progressLatch.await(10, TimeUnit.SECONDS)
        assertThat(progressMappingsReceived).isFalse()

        val finished = finishLatch.await(30, TimeUnit.SECONDS)
        assertThat(finished).isTrue()

        assertThat(finishSourceMappings).isNotNull()
        assertThat(finishDestinationMappings).isNotNull()
        assertThat(finishSourceMappings).hasSize(numFiles)
        assertThat(finishDestinationMappings).hasSize(numFiles)
    }

    @Test
    fun testCopyFiles_mappingsContainMediaStoreUris() {
        val stubProviderHelper = testFilesRule.docsHelper
        val rootDir0 = stubProviderHelper.getRoot(StubProvider.ROOT_0_ID)

        val testUri = stubProviderHelper.createFolder(rootDir0, "test_mediastore")
        val uris = ArrayList<Uri>()
        uris.add(stubProviderHelper.createDocument(testUri, "text/plain", "test_file.txt"))

        val extras = Bundle().apply { putParcelableArrayList(ARG_URIS, uris) }

        var receivedSourceUris: ArrayList<Uri>? = null
        var receivedDestinationUris: ArrayList<Uri>? = null
        val finishLatch = CountDownLatch(1)
        val callback =
            Messenger(
                object : Handler(Looper.getMainLooper()) {
                    override fun handleMessage(msg: Message) {
                        if (msg.what == CB_MSG_FINISH) {
                            val data = msg.data
                            receivedSourceUris =
                                BundleCompat.getParcelableArrayList(
                                    data,
                                    CB_ARG_CREATED_SOURCE_URIS,
                                    Uri::class.java,
                                )
                            receivedDestinationUris =
                                BundleCompat.getParcelableArrayList(
                                    data,
                                    CB_ARG_CREATED_URIS,
                                    Uri::class.java,
                                )
                            finishLatch.countDown()
                        }
                    }
                }
            )
        extras.putParcelable(ARG_CALLBACK, callback)

        provider.call(METHOD_COPY, null, extras)

        val finished = finishLatch.await(30, TimeUnit.SECONDS)
        assertThat(finished).isTrue()

        assertThat(receivedSourceUris).isNotNull()
        assertThat(receivedDestinationUris).isNotNull()
        assertThat(receivedSourceUris!![0]).isEqualTo(uris[0])
        // Destination URI should be a MediaStore URI, not an ExternalStorageProvider URI
        assertThat(receivedDestinationUris!![0].authority).isEqualTo("media")
    }

    companion object {
        private const val METHOD_MOVE = "moveToHomeScreen"
        private const val METHOD_COPY = "copyToHomeScreen"
        private const val METHOD_MOVE_OR_COPY = "moveOrCopyToHomeScreen"
        private const val ARG_URIS = "uris"
        private const val ARG_CALLBACK = "callback"
        private const val RET_SUCCESS = "success"
        private const val CB_ARG_PROGRESS = "progress"
        private const val CB_ARG_CREATED_SOURCE_URIS = "createdSourceUris"
        private const val CB_ARG_CREATED_URIS = "createdUris"
        private const val CB_ARG_FAILED_URIS = "failedUris"
        private const val CB_MSG_PROGRESS = 1
        private const val CB_MSG_FINISH = 2
    }
}
