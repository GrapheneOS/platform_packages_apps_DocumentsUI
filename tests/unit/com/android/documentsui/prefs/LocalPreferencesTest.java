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

package com.android.documentsui.prefs;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import androidx.test.InstrumentationRegistry;
import androidx.test.filters.SmallTest;
import androidx.test.runner.AndroidJUnit4;

import com.android.documentsui.sorting.SortDimension;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
@SmallTest
public class LocalPreferencesTest {

    private Context mContext;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getTargetContext();
        // Clear preferences before each test
        mContext.getSharedPreferences("com.android.documentsui_preferences", Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit();
    }

    @Test
    public void testSetUserSort() {
        LocalPreferences.setUserSort(mContext, 1, SortDimension.SORT_DIRECTION_DESCENDING);

        assertEquals(1, LocalPreferences.getSavedSortDimensionId(mContext, -1));
        assertEquals(
                SortDimension.SORT_DIRECTION_DESCENDING,
                LocalPreferences.getSavedSortDirection(mContext, -1));
    }

    @Test
    public void testGetSavedSort_Fallback() {
        assertEquals(10, LocalPreferences.getSavedSortDimensionId(mContext, 10));
        assertEquals(20, LocalPreferences.getSavedSortDirection(mContext, 20));
    }
}
