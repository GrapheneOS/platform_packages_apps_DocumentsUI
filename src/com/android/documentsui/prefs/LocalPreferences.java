/*
 * Copyright (C) 2013 The Android Open Source Project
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

import static com.android.documentsui.base.State.MODE_UNKNOWN;
import static com.android.documentsui.util.FlagUtils.isUseMaterial3FlagEnabled;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import androidx.annotation.IntDef;
import androidx.annotation.VisibleForTesting;

import com.android.documentsui.base.RootInfo;
import com.android.documentsui.base.State.ViewMode;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/**
 * Methods for accessing the local preferences.
 */
public class LocalPreferences {
    private static final String ROOT_VIEW_MODE_PREFIX = "rootViewMode-";
    private static final String SORT_DIMENSION_ID = "sortDimensionId";
    private static final String SORT_DIRECTION = "sortDirection";
    private static final String VIEW_MODE_STATE = "viewModeState";
    private static final String SHOW_HIDDEN_FILES = "showHiddenFiles";
    public static final String KEY_SUMMARY_ENABLED = "summaryEnabled";
    public static final String KEY_SUMMARY_CONSENT_STATUS = "summaryConsentStatus";
    public static final String KEY_SUMMARY_CONSENT_TIMESTAMP = "summaryConsentTimestamp";

    /** User hasn't answered anything. */
    public static final int CONSENT_UNKNOWN = 0;

    /** User has accepted to enable the feature. */
    public static final int CONSENT_ACCEPTED = 1;

    /** User has answered "not now", so we might prompt again. */
    public static final int CONSENT_DEFERRED = 2;

    /** User has answered "Don't ask me again". */
    public static final int CONSENT_REJECTED = 3;

    @IntDef(
            flag = false,
            value = {
                CONSENT_UNKNOWN,
                CONSENT_ACCEPTED,
                CONSENT_DEFERRED,
                CONSENT_REJECTED,
            })
    @Retention(RetentionPolicy.SOURCE)
    public @interface ConsentStatus {}

    /** Returns if the summary preference is enabled. */
    public static Boolean isSummaryEnabled(Context context) {
        return getPrefs(context).getBoolean(KEY_SUMMARY_ENABLED, false);
    }

    /** Sets the summary consent status and timestamp. */
    public static void setSummaryConsent(Context context, @ConsentStatus int status) {
        setSummaryConsent(context, status, System.currentTimeMillis());
    }

    /** Sets the summary consent status and timestamp. */
    @VisibleForTesting
    public static void setSummaryConsent(
            Context context, @ConsentStatus int status, long timestamp) {
        boolean isEnabled = status == CONSENT_ACCEPTED;
        getPrefs(context)
                .edit()
                .putBoolean(KEY_SUMMARY_ENABLED, isEnabled)
                .putInt(KEY_SUMMARY_CONSENT_STATUS, status)
                .putLong(KEY_SUMMARY_CONSENT_TIMESTAMP, timestamp)
                .apply();
    }

    /** Returns the summary consent status. */
    @VisibleForTesting
    public static @ConsentStatus int getSummaryConsent(Context context) {
        return getPrefs(context).getInt(KEY_SUMMARY_CONSENT_STATUS, CONSENT_UNKNOWN);
    }

    /** Returns the summary consent timestamp. */
    @VisibleForTesting
    public static long getSummaryConsentTimestamp(Context context) {
        return getPrefs(context).getLong(KEY_SUMMARY_CONSENT_TIMESTAMP, 0);
    }

    public static @ViewMode int getViewMode(Context context, RootInfo root,
            @ViewMode int fallback) {
        if (isUseMaterial3FlagEnabled()) {
            return getPrefs(context).getInt(VIEW_MODE_STATE, fallback);
        }
        return getPrefs(context).getInt(createKey(ROOT_VIEW_MODE_PREFIX, root), fallback);
    }

    /** Returns if hidden files should be shown. */
    public static boolean getShowHiddenFiles(Context context, boolean fallback) {
        return getPrefs(context).getBoolean(SHOW_HIDDEN_FILES, fallback);
    }

    public static void setViewMode(Context context, RootInfo root, @ViewMode int viewMode) {
        assert(viewMode != MODE_UNKNOWN);
        if (isUseMaterial3FlagEnabled()) {
            getPrefs(context).edit().putInt(VIEW_MODE_STATE, viewMode).apply();
        } else {
            getPrefs(context).edit()
                    .putInt(createKey(ROOT_VIEW_MODE_PREFIX, root), viewMode)
                    .apply();
        }
    }

    /** Sets if hidden files should be shown. */
    @VisibleForTesting
    public static void setShowHiddenFiles(Context context, boolean showHiddenFiles) {
        getPrefs(context).edit()
                .putBoolean(SHOW_HIDDEN_FILES, showHiddenFiles)
                .apply();
    }

    private static SharedPreferences getPrefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    private static String createKey(String prefix, RootInfo root) {
        return prefix + root.authority + root.rootId;
    }

    public static final int PERMISSION_ASK = 0;
    public static final int PERMISSION_ASK_AGAIN = 1;
    public static final int PERMISSION_NEVER_ASK = -1;

    @IntDef(flag = true, value = {
            PERMISSION_ASK,
            PERMISSION_ASK_AGAIN,
            PERMISSION_NEVER_ASK,
    })
    @Retention(RetentionPolicy.SOURCE)
    public @interface PermissionStatus {}

    public static boolean shouldBackup(String s) {
        return (s != null) ? s.startsWith(ROOT_VIEW_MODE_PREFIX) : false;
    }

    /** Saves the user's preferred sort dimension and direction globally. */
    public static void setUserSort(Context context, int dimensionId, int direction) {
        getPrefs(context)
                .edit()
                .putInt(SORT_DIMENSION_ID, dimensionId)
                .putInt(SORT_DIRECTION, direction)
                .apply();
    }

    /** Retrieves the globally saved sort dimension ID. */
    public static int getSavedSortDimensionId(Context context, int fallback) {
        return getPrefs(context).getInt(SORT_DIMENSION_ID, fallback);
    }

    /** Retrieves the globally saved sort direction. */
    public static int getSavedSortDirection(Context context, int fallback) {
        return getPrefs(context).getInt(SORT_DIRECTION, fallback);
    }
}
