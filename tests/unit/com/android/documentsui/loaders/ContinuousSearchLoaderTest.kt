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
package com.android.documentsui.loaders

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.platform.test.annotations.EnableFlags
import android.provider.DocumentsContract.Document
import androidx.test.filters.SmallTest
import com.android.documentsui.ContentLock
import com.android.documentsui.LockingContentObserver
import com.android.documentsui.base.Lookup
import com.android.documentsui.base.RootInfo
import com.android.documentsui.flags.Flags.FLAG_CONTINUOUS_SEARCH
import com.android.documentsui.flags.Flags.FLAG_IN_MEMORY_SORTING
import com.android.documentsui.flags.Flags.FLAG_USE_MATERIAL3
import com.android.documentsui.flags.Flags.FLAG_USE_SEARCH_V2_READ_ONLY
import com.android.documentsui.queries.SearchableLocation
import com.android.documentsui.sorting.SortModel
import com.android.documentsui.testing.TestCursor
import com.android.documentsui.testing.TestProvidersAccess
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import org.junit.Test
import org.junit.experimental.runners.Enclosed
import org.junit.runner.RunWith
import org.mockito.Mockito

private fun createContinuousLoader(
    context: Context,
    contentLock: ContentLock,
    searchLocations: Collection<SearchableLocation>,
    queryOptions: QueryOptions,
    query: String,
    mimeLookup: Lookup<String, String>,
    sortModel: SortModel,
    semanticSearchRootInfo: RootInfo?,
): ContinuousSearchLoader {
    return ContinuousSearchLoader(
        context,
        searchLocations,
        semanticSearchRootInfo,
        mimeLookup,
        contentLock,
        query,
        queryOptions,
        sortModel,
    )
}

@RunWith(Enclosed::class)
class ContinuousSearchLoaderTest {
    @SmallTest
    @EnableFlags(FLAG_CONTINUOUS_SEARCH, FLAG_USE_SEARCH_V2_READ_ONLY, FLAG_USE_MATERIAL3)
    class ParametrizedTests(testParams: LoaderTestParams) :
        SearchLoaderTest.ParametrizedTests(testParams) {
        override fun createLoader(
            context: Context,
            contentLock: ContentLock,
            contentObserver: LockingContentObserver,
            executorService: ExecutorService,
            searchLocations: Collection<SearchableLocation>,
            queryOptions: QueryOptions,
            query: String,
            mimeLookup: Lookup<String, String>,
            sortModel: SortModel,
            semanticSearchRootInfo: RootInfo?,
        ) =
            createContinuousLoader(
                context,
                contentLock,
                searchLocations,
                queryOptions,
                query,
                mimeLookup,
                sortModel,
                semanticSearchRootInfo,
            )
    }

    @SmallTest
    @EnableFlags(FLAG_CONTINUOUS_SEARCH, FLAG_USE_SEARCH_V2_READ_ONLY, FLAG_USE_MATERIAL3)
    class SemanticSearchProviderTests(testParams: SemanticSearchProviderTestParams) :
        SearchLoaderTest.SemanticSearchProviderTests(testParams) {

        override fun createLoader(
            context: Context,
            contentLock: ContentLock,
            contentObserver: LockingContentObserver,
            executorService: ExecutorService,
            searchLocations: Collection<SearchableLocation>,
            queryOptions: QueryOptions,
            query: String,
            mimeLookup: Lookup<String, String>,
            sortModel: SortModel,
            semanticSearchRootInfo: RootInfo?,
        ) =
            createContinuousLoader(
                context,
                contentLock,
                searchLocations,
                queryOptions,
                query,
                mimeLookup,
                sortModel,
                semanticSearchRootInfo,
            )
    }

    @SmallTest
    class SemanticSearchSubtreeTests(testParams: SubtreeTestParams) :
        SearchLoaderTest.SemanticSearchSubtreeTests(testParams) {
        override fun createLoader(
            context: Context,
            contentLock: ContentLock,
            contentObserver: LockingContentObserver,
            executorService: ExecutorService,
            searchLocations: Collection<SearchableLocation>,
            queryOptions: QueryOptions,
            query: String,
            mimeLookup: Lookup<String, String>,
            sortModel: SortModel,
            semanticSearchRootInfo: RootInfo?,
        ) =
            createContinuousLoader(
                context,
                contentLock,
                searchLocations,
                queryOptions,
                query,
                mimeLookup,
                sortModel,
                semanticSearchRootInfo,
            )
    }

    @SmallTest
    @EnableFlags(FLAG_CONTINUOUS_SEARCH, FLAG_USE_SEARCH_V2_READ_ONLY, FLAG_USE_MATERIAL3)
    class PlainTests : SearchLoaderTest.PlainTests() {
        override fun createLoader(
            context: Context,
            contentLock: ContentLock,
            contentObserver: LockingContentObserver,
            executorService: ExecutorService,
            searchLocations: Collection<SearchableLocation>,
            queryOptions: QueryOptions,
            query: String,
            mimeLookup: Lookup<String, String>,
            sortModel: SortModel,
            semanticSearchRootInfo: RootInfo?,
        ) =
            createContinuousLoader(
                context,
                contentLock,
                searchLocations,
                queryOptions,
                query,
                mimeLookup,
                sortModel,
                semanticSearchRootInfo,
            )

        @Test
        fun testExecutorServiceIsShutDownWhenLoaderIsRecreated() {
            val loader =
                createLoader(
                    activity,
                    ContentLock(),
                    LockingContentObserver(ContentLock()) {},
                    Executors.newSingleThreadExecutor(),
                    emptyList(),
                    QueryOptions(10, ALL_RESULTS, null, null, false, null, Bundle()),
                    "",
                    { null },
                    environment.state.sortModel,
                    null,
                )
            expect.that(loader.isExecutorShutDown()).isFalse()
            loader.reset()
            expect.that(loader.isExecutorShutDown()).isTrue()
        }

        @Test
        fun testResetWithoutStartLoading() {
            val loader =
                createLoader(
                    activity,
                    ContentLock(),
                    LockingContentObserver(ContentLock()) {},
                    Executors.newSingleThreadExecutor(),
                    emptyList(),
                    QueryOptions(10, ALL_RESULTS, null, null, false, null, Bundle()),
                    "",
                    { null },
                    environment.state.sortModel,
                    null,
                )
            // Should not throw any exception.
            loader.reset()
        }

        @Test
        @EnableFlags(
            FLAG_CONTINUOUS_SEARCH,
            FLAG_USE_SEARCH_V2_READ_ONLY,
            FLAG_USE_MATERIAL3,
            FLAG_IN_MEMORY_SORTING,
        )
        fun testLoadInBackground_usesInMemorySort_whenOneSourceSorted_andFlagEnabled() {
            val root = TestProvidersAccess.DOWNLOADS
            val location = SearchableLocation(root)
            val spySortModel = Mockito.spy(environment.state.sortModel)

            val loader =
                createLoader(
                    activity,
                    ContentLock(),
                    LockingContentObserver(ContentLock()) {},
                    Executors.newSingleThreadExecutor(),
                    listOf(location),
                    QueryOptions(10, ALL_RESULTS, null, null, false, null, Bundle()),
                    "query",
                    { null },
                    spySortModel,
                    null,
                )

            // Setup a cursor that reports it is already sorted.
            val sortedCursor =
                TestCursor(arrayOf(Document.COLUMN_DOCUMENT_ID)).apply {
                    extras =
                        Bundle().apply {
                            putStringArray(
                                ContentResolver.EXTRA_HONORED_ARGS,
                                arrayOf(
                                    ContentResolver.QUERY_ARG_SORT_COLUMNS,
                                    ContentResolver.QUERY_ARG_SORT_DIRECTION,
                                ),
                            )
                        }
                }
            environment.mockProviders[root.authority]?.setNextCursor(sortedCursor)

            loader.loadInBackground()

            // Verify that sortCursor WAS called with 3 arguments.
            Mockito.verify(spySortModel, Mockito.atLeastOnce())
                .sortCursor(Mockito.any(), Mockito.any(), Mockito.eq(true))
        }
    }
}
