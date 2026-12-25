package com.vanipy.tindak;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * The last content fetch that carried a feed payload: the validator the host
 * gave, the bytes it served and the payload found in them, kept in the app's
 * private files. The next sync sends the validator back, and a 304 reuses these
 * bytes instead of downloading the feed again (his review choice 2026-12-11:
 * cache unchanged feed data, avoid downloading bytes again where the feed
 * supports conditional requests).
 *
 * Only a response that actually carried a payload is stored, and only up to
 * {@link #MAX_BYTES}, so this never becomes a general page cache. A host that
 * sends no validator, or a viewer that serves a new address per revision,
 * simply never answers 304: the sync then downloads as it always did.
 */
public final class FetchCache {
    static final long MAX_BYTES = 256 * 1024;

    private FetchCache() {}

    /** Every JCA implementation has SHA-256; a test swaps this to prove the failure is loud. */
    static String digestAlgorithm = "SHA-256";

    static File dir(Context c) {
        return new File(c.getFilesDir(), "fetch-cache");
    }

    /** Stable file name for one URL. */
    static String key(String url) {
        try {
            MessageDigest md = MessageDigest.getInstance(digestAlgorithm);
            byte[] d = md.digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 16; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (Exception e) {
            // Never a silent miss: a cache that cannot name its files would
            // quietly stop reusing the feed, which looks like a slow sync.
            throw new IllegalStateException("feed cache cannot hash with " + digestAlgorithm, e);
        }
    }

    private static File file(Context c, String url, String suffix) {
        return new File(dir(c), key(url) + suffix);
    }

    static String etag(Context c, String url) {
        String s = readText(file(c, url, ".etag"));
        return s == null ? "" : s;
    }

    static String payload(Context c, String url) {
        return readText(file(c, url, ".payload"));
    }

    static byte[] body(Context c, String url) {
        File f = file(c, url, ".body");
        if (!f.isFile()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Remember one served response. Anything that cannot be reused later (no
     * validator, no payload, oversized body) clears the entry instead of leaving
     * a half-usable one behind, so a 304 always has both a body and a payload.
     */
    static void save(Context c, String url, String etag, byte[] body, String payload) {
        File dir = dir(c);
        File bodyFile = file(c, url, ".body");
        File etagFile = file(c, url, ".etag");
        File payloadFile = file(c, url, ".payload");
        if (etag == null || etag.isEmpty() || payload == null || payload.isEmpty()
                || body == null || body.length == 0 || body.length > MAX_BYTES) {
            clear(c, url);
            return;
        }
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            write(bodyFile, body);
            write(etagFile, etag.getBytes(StandardCharsets.UTF_8));
            write(payloadFile, payload.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            clear(c, url);
        }
    }

    static void clear(Context c, String url) {
        for (String suffix : new String[]{".body", ".etag", ".payload"}) {
            File f = file(c, url, suffix);
            if (f.isFile()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    private static void write(File f, byte[] bytes) throws IOException {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(bytes);
        }
    }

    private static String readText(File f) {
        if (!f.isFile()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (IOException e) {
            return null;
        }
    }
}
