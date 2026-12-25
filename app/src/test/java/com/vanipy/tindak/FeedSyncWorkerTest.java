package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;
import androidx.work.ListenableWorker;
import androidx.work.testing.TestWorkerBuilder;
import androidx.work.testing.WorkManagerTestInitHelper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * The background sync. It runs whether or not the app is open, so it has three
 * honest outcomes: nothing to do on a phone that is not paired or has no
 * address, success when the fetch reported one, and a retry when the fetch
 * failed or did not answer inside its window. A retry is what keeps WorkManager
 * backing off instead of the process crash-looping over a fetch a manual sync
 * can also do.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class FeedSyncWorkerTest {
    private Context c;

    @Before
    public void setUp() {
        c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE).edit().clear().commit();
        WorkManagerTestInitHelper.initializeTestWorkManager(c);
    }

    @Test
    public void anUnpairedPhoneHasNothingToSync() {
        assertEquals(ListenableWorker.Result.success(), FeedSyncWorker.runSync(c, 1, TimeUnit.SECONDS));
    }

    @Test
    public void aPairedPhoneWithNoAddressHasNothingToSync() {
        Prefs.saveKeys(c, "priv", "pub");
        assertEquals(ListenableWorker.Result.success(), FeedSyncWorker.runSync(c, 1, TimeUnit.SECONDS));
    }

    @Test
    public void doWorkOnAnUnpairedPhoneReturnsImmediately() {
        // The work manager entry point must not wait for a sync that cannot happen.
        FeedSyncWorker worker = TestWorkerBuilder.from(c, FeedSyncWorker.class,
                Executors.newSingleThreadExecutor()).build();
        assertEquals(ListenableWorker.Result.success(), worker.doWork());
    }

    @Test
    public void aSyncThatReportsSuccessEndsTheWork() throws Exception {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.ensureBuiltInDemo(c);
        // A configured phone in demo mode: the bundled demo answers without a
        // network, and the sync reports success rather than a retry.
        Prefs.configureFeeds(c, "https://example.org/feed.txt", "https://example.org/demo.txt", false);
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        assertEquals(ListenableWorker.Result.success(), FeedSyncWorker.runSync(c, 5, TimeUnit.SECONDS));
    }

    @Test
    public void aSyncThatReportsFailureAsksForARetry() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "http://example.org/feed.txt"); // refused before any fetch
        assertEquals(ListenableWorker.Result.retry(), FeedSyncWorker.runSync(c, 5, TimeUnit.SECONDS));
    }

    @Test
    public void aSyncThatNeverAnswersAsksForARetry() throws Exception {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "https://127.0.0.1:1/feed.txt");
        // The fetch is posted to the main thread; nothing runs it here, which is
        // exactly the case the wait exists for.
        assertEquals(ListenableWorker.Result.retry(), FeedSyncWorker.runSync(c, 0, TimeUnit.SECONDS));
    }

    @Test
    public void anInterruptedWaitAsksForARetryAndKeepsTheInterrupt() throws Exception {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "https://127.0.0.1:1/feed.txt");
        AtomicReference<ListenableWorker.Result> result = new AtomicReference<>();
        AtomicBoolean stillInterrupted = new AtomicBoolean();
        Thread t = new Thread(() -> {
            result.set(FeedSyncWorker.runSync(c, 30, TimeUnit.SECONDS));
            stillInterrupted.set(Thread.currentThread().isInterrupted());
        });
        t.start();
        waitUntilWaiting(t);
        t.interrupt();
        t.join(5000);
        assertEquals(ListenableWorker.Result.retry(), result.get());
        assertTrue("the interrupt is restored for the caller", stillInterrupted.get());
    }

    private static void waitUntilWaiting(Thread t) throws InterruptedException {
        for (int i = 0; i < 200 && t.getState() != Thread.State.WAITING
                && t.getState() != Thread.State.TIMED_WAITING; i++) {
            Thread.sleep(10);
        }
        assertTrue("the sync is waiting for its callback, state=" + t.getState(),
                t.getState() == Thread.State.WAITING || t.getState() == Thread.State.TIMED_WAITING);
    }
}
