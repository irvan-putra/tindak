package com.vanipy.tindak;

import static org.junit.Assert.assertArrayEquals;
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
}
