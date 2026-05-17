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

import android.content.Context
import android.platform.test.annotations.EnableFlags
import androidx.loader.content.Loader
import androidx.test.filters.SmallTest
import com.android.documentsui.ContentLock
import com.android.documentsui.DirectoryResult
import com.android.documentsui.LockingContentObserver
import com.android.documentsui.base.Lookup
import com.android.documentsui.base.RootInfo
import com.android.documentsui.flags.Flags.FLAG_CONTINUOUS_SEARCH
import com.android.documentsui.flags.Flags.FLAG_USE_MATERIAL3
import com.android.documentsui.flags.Flags.FLAG_USE_SEARCH_V2_READ_ONLY
import com.android.documentsui.queries.SearchableLocation
import com.android.documentsui.sorting.SortModel
import java.util.concurrent.ExecutorService
import org.junit.experimental.runners.Enclosed
import org.junit.runner.RunWith

private fun createContinuousLoader(
    context: Context,
    contentLock: ContentLock,
    executorService: ExecutorService,
    searchLocations: Collection<SearchableLocation>,
    queryOptions: QueryOptions,
    query: String,
    mimeLookup: Lookup<String, String>,
    sortModel: SortModel,
    semanticSearchRootInfo: RootInfo?,
): Loader<DirectoryResult?> {
    return ContinuousSearchLoader(
        context,
        searchLocations,
        semanticSearchRootInfo,
        mimeLookup,
        contentLock,
        query,
        queryOptions,
        sortModel,
        executorService,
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
                executorService,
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
                executorService,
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
                executorService,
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
                executorService,
                searchLocations,
                queryOptions,
                query,
                mimeLookup,
                sortModel,
                semanticSearchRootInfo,
            )
    }
}
