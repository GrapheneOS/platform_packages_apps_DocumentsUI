/*
 * Copyright (C) 2019 The Android Open Source Project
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

package com.android.documentsui;

import static com.android.documentsui.base.SharedMinimal.DEBUG;
import static com.android.documentsui.base.SharedMinimal.TAG;

import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A custom {@link ContentObserver} which constructed by a {@link ContentLock}
 * and a {@link Runnable} callback. It will callback when it's onChange and ContentLock is unlock.
 */
public final class LockingContentObserver extends ContentObserver {
    private final ContentLock mLock;
    private final Runnable mContentChangedCallback;

    /** Remembers if we blocked some notification so that we can post them, once unblocked. */
    private final AtomicBoolean mHasPending = new AtomicBoolean(false);

    /** Remembers if the change notifications are paused. */
    private final AtomicBoolean mPaused = new AtomicBoolean(false);

    public LockingContentObserver(ContentLock lock, Runnable contentChangedCallback) {
        this(new Handler(Looper.getMainLooper()), lock, contentChangedCallback);
    }

    public LockingContentObserver(
            Handler handler, ContentLock lock, Runnable contentChangedCallback) {
        super(handler);
        mLock = lock;
        mContentChangedCallback = contentChangedCallback;
    }

    /**
     * Sets whether this observer is paused or not. In the paused state the change notifications are
     * not propagated. However, the observer remembers if it ignored any notifications. Once
     * unpaused, if any notifications were suppressed, a single onChange notification, for all those
     * suppressed notifications, is generated.
     *
     * @param paused Whether or not the observer is paused.
     */
    public void setPaused(boolean paused) {
        if (mPaused.compareAndSet(!paused, paused)) {
            if (mHasPending.compareAndSet(true, false)) {
                if (DEBUG) {
                    Log.d(TAG, "Triggering a pending request.");
                }
                onChange(true);
            }
        }
    }

    @Override
    public boolean deliverSelfNotifications() {
        return true;
    }

    @Override
    public void onChange(boolean selfChange) {
        if (mPaused.get()) {
            if (DEBUG) {
                Log.d(TAG, "Change dropped due to pause.");
            }
            mHasPending.set(true);
            return;
        }
        if (DEBUG) {
            Log.d(TAG, "Content updated.");
        }
        mLock.runWhenUnlocked(mContentChangedCallback);
    }
}
