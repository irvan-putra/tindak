package com.vanipy.tindak;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.nio.charset.StandardCharsets;

/**
 * The feed fetch keeps the bytes and the payload of the last response that
 * carried a payload, together with the host's own validator, so a 304 can reuse
 * them instead of downloading the feed again. An entry is only useful when all
 * three parts are there: anything else is cleared rather than half-kept, because
 * a 304 with a body but no payload would fail a sync that used to work.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 32)
public class FetchCacheTest {
    private static final String URL = "https://files.synthetic.test/feed/1";
    private static final String OTHER = "https://files.synthetic.test/feed/2";
    private Context c;

    @Before
    public void init() {
        c = RuntimeEnvironment.getApplication();
        FetchCache.clear(c, URL);
        FetchCache.clear(c, OTHER);
    }

    @Test
    public void savesAndReadsBackTheThreeParts() {
        FetchCache.save(c, URL, "\"abc\"", "body-bytes".getBytes(), "IFW1.payloadpayloadpayload");
        assertEquals("\"abc\"", FetchCache.etag(c, URL));
        assertEquals("IFW1.payloadpayloadpayload", FetchCache.payload(c, URL));
        assertArrayEquals("body-bytes".getBytes(), FetchCache.body(c, URL));
    }

    @Test
    public void differentAddressesDoNotShareAnEntry() {
        FetchCache.save(c, URL, "\"abc\"", "one".getBytes(), "IFW1.one");
        assertNull(FetchCache.payload(c, OTHER));
        assertEquals("", FetchCache.etag(c, OTHER));
        assertNull(FetchCache.body(c, OTHER));
    }

    @Test
    public void withoutAValidatorNothingIsKept() {
        FetchCache.save(c, URL, "\"abc\"", "one".getBytes(), "IFW1.one");
        FetchCache.save(c, URL, "", "two".getBytes(), "IFW1.two");
        assertNull(FetchCache.payload(c, URL));
        assertEquals("", FetchCache.etag(c, URL));
        assertNull(FetchCache.body(c, URL));
    }

    @Test
    public void withoutAPayloadNothingIsKept() {
        FetchCache.save(c, URL, "\"abc\"", "one".getBytes(), "IFW1.one");
        FetchCache.save(c, URL, "\"def\"", "two".getBytes(), "");
        assertNull(FetchCache.payload(c, URL));
        assertNull(FetchCache.body(c, URL));
    }

    @Test
    public void anOversizedBodyIsNotKept() {
        byte[] big = new byte[(int) FetchCache.MAX_BYTES + 1];
        FetchCache.save(c, URL, "\"abc\"", big, "IFW1.payload");
        assertNull(FetchCache.body(c, URL));
        assertNull(FetchCache.payload(c, URL));
    }

    @Test
    public void nothingIsLeftBehindAfterAClear() {
        FetchCache.save(c, URL, "\"abc\"", "one".getBytes(), "IFW1.one");
        FetchCache.clear(c, URL);
        File dir = FetchCache.dir(c);
        File[] left = dir.listFiles();
        assertTrue(left == null || left.length == 0);
    }

    @Test
    public void everyPartMustBeUsableOrNothingIsKept() {
        FetchCache.save(c, URL, "\"abc\"", "one".getBytes(), "IFW1.one");
        FetchCache.save(c, URL, null, "one".getBytes(), "IFW1.one");
        assertNull("no validator", FetchCache.body(c, URL));
        FetchCache.save(c, URL, "\"abc\"", null, "IFW1.one");
        assertNull("no bytes", FetchCache.body(c, URL));
        FetchCache.save(c, URL, "\"abc\"", new byte[0], "IFW1.one");
        assertNull("empty bytes", FetchCache.body(c, URL));
        FetchCache.save(c, URL, "\"abc\"", "one".getBytes(), null);
        assertNull("no payload", FetchCache.body(c, URL));
    }

    @Test
    public void anUnreadableEntryReadsAsAbsentRatherThanBreakingTheSync() throws Exception {
        FetchCache.save(c, URL, "\"abc\"", "one".getBytes(), "IFW1.one");
        File payload = new File(FetchCache.dir(c), FetchCache.key(URL) + ".payload");
        File body = new File(FetchCache.dir(c), FetchCache.key(URL) + ".body");
        assertTrue(payload.setReadable(false));
        assertTrue(body.setReadable(false));
        try {
            assertNull("an unreadable payload is not a payload", FetchCache.payload(c, URL));
            assertNull("an unreadable body is not a body", FetchCache.body(c, URL));
        } finally {
            payload.setReadable(true);
            body.setReadable(true);
        }
    }

    @Test
    public void anUnwritableCacheFolderLeavesNoHalfEntry() throws Exception {
        File dir = FetchCache.dir(c);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        assertTrue(dir.setWritable(false));
        try {
            FetchCache.save(c, URL, "\"abc\"", "one".getBytes(), "IFW1.one");
            assertNull("nothing was written", FetchCache.body(c, URL));
        } finally {
            dir.setWritable(true);
        }
    }

    @Test
    public void aFilesFolderThatCannotBeWrittenLeavesNoCacheAtAll() throws Exception {
        File files = c.getFilesDir();
        File dir = FetchCache.dir(c);
        assertFalse("the folder is only created by a save", dir.isDirectory());
        assertTrue(files.setWritable(false));
        try {
            FetchCache.save(c, URL, "\"abc\"", "one".getBytes(), "IFW1.one");
            assertFalse("no cache folder was created", dir.isDirectory());
        } finally {
            files.setWritable(true);
        }
    }

    @Test
    public void aMissingDigestFailsLoudlyInsteadOfLosingTheCache() {
        // A cache that cannot name its files would quietly stop reusing the
        // feed, which looks like a slow sync rather than a fault.
        String real = FetchCache.digestAlgorithm;
        FetchCache.digestAlgorithm = "NOT-A-DIGEST";
        try {
            IllegalStateException e = assertThrows(IllegalStateException.class, () -> FetchCache.key(URL));
            assertTrue(e.getMessage().contains("NOT-A-DIGEST"));
        } finally {
            FetchCache.digestAlgorithm = real;
        }
    }

    @Test
    public void theKeyIsStableForOneAddressAndDifferentForAnother() {
        assertEquals(FetchCache.key(URL), FetchCache.key(URL));
        assertFalse(FetchCache.key(URL).equals(FetchCache.key(OTHER)));
        assertEquals(32, FetchCache.key(URL).length());
        assertEquals(FetchCache.key(URL),
                new String(FetchCache.key(URL).getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));
    }
}
