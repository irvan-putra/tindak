package com.vanipy.tindak;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fetches the Instinct Files feed page. Files serves page content through its own
 * viewer lease, so this drives a hidden WebView through the public page exactly like
 * a browser and captures the response bytes the page itself receives (the feed
 * payload is embedded in the page's compiled content). No private API is called:
 * every request is one the public viewer makes. Subresource responses on the content
 * host are fetched manually so we can read the bytes; cookies stay in the
 * CookieManager both ways.
 */
public class SyncEngine {
    private SyncEngine() { }

    // Build-time config (local.properties -> BuildConfig), never hardcoded in source:
    // the public repo ships without an endpoint and reports "feed URL not configured".
    public static final String FEED_URL = BuildConfig.FEED_URL;
    /**
     * Canonical feed address: drops the Files viewer's "?preview=<revision>" pin.
     * The viewer writes the revision it served into the address bar, so a copied
     * feed URL can carry that param. The pin works signed-out only while that
     * revision is the current published one; after a newer publish the pinned
     * revision turns owner-only, the WebView gets a sign-in wall instead of the
     * payload, and sync fails with "payload not found on page" (phone-observed
     * on 0.5.9). Other query params and any fragment are preserved.
     */
    public static String canonicalFeedUrl(String url) {
        if (url == null) return "";
        String u = url.trim();
        int hash = u.indexOf('#');
        String fragment = hash >= 0 ? u.substring(hash) : "";
        if (hash >= 0) u = u.substring(0, hash);
        int q = u.indexOf('?');
        if (q < 0) return u + fragment;
        String base = u.substring(0, q);
        StringBuilder kept = new StringBuilder();
        for (String param : u.substring(q + 1).split("&")) {
            if (param.isEmpty()) continue;
            int eq = param.indexOf('=');
            String name = eq >= 0 ? param.substring(0, eq) : param;
            if (name.equals("preview")) continue;
            if (kept.length() > 0) kept.append('&');
            kept.append(param);
        }
        return kept.length() == 0 ? base + fragment : base + "?" + kept + fragment;
    }
    /** Effective feed address: an on-device entry (public unconfigured builds) wins over build config. */
    public static String effectiveFeedUrl(Context c) {
        String onDevice = Prefs.feedUrl(c);
        return canonicalFeedUrl(onDevice.isEmpty() ? FEED_URL : onDevice);
    }
    /**
     * The Files host whose pages wrap the payload in a viewer. Every other address
     * is read as a plain payload file: the response body is the feed itself.
     */
    private static final String FILES_HOST = "files.instinct.com";
    /**
     * Addresses the "Set up real feed" dialog accepts: any https address, because a
     * feed is either a Files page or a plain payload file on whatever host its
     * publisher has - a friend's own Pages site included. http, file:// and anything
     * without a host are refused, so a pasted address cannot come in over plaintext
     * or point at the phone's own storage.
     */
    public static boolean isAcceptedFeedAddress(String url) {
        String u = canonicalFeedUrl(url);
        if (!u.startsWith("https://")) return false;
        return !hostOf(u).isEmpty();
    }
    /** True when the address is a plain payload file rather than a Files viewer page. */
    public static boolean isStaticFeed(String url) {
        String host = hostOf(url);
        return !host.isEmpty() && !FILES_HOST.equalsIgnoreCase(host);
    }
    /** Host of an address, or "" when it has none. */
    static String hostOf(String url) {
        try {
            return new java.net.URL(url).getHost();
        } catch (Exception e) {
            return "";
        }
    }
    private static final Pattern PAYLOAD = Pattern.compile("IFW1\\.([A-Za-z0-9_\\-]{40,})");
    /**
     * The payload a response body carries, or null when it carries none.
     * "AWAITING" is the published-but-not-ready marker: the body says the list has
     * not been published yet, which is a state to report, not a failure to retry.
     */
    static String payloadIn(String body) {
        Matcher m = PAYLOAD.matcher(body);
        if (m.find()) return m.group(1);
        if (body.contains("IFW0.awaiting-pairing")) return "AWAITING";
        return null;
    }
    private static final long TIMEOUT_MS = 90000;

    public interface Callback {
        void onDone(boolean ok, String message);
        /**
         * Honest progress only: stage "page" = the WebView's own page-load
         * progress (done/total = percent/100); stage "data" = bytes actually
         * read from a feed subresource fetch (total = its Content-Length, -1
         * when the server gave none). No invented totals. Default: ignore.
         */
        default void onProgress(String stage, long done, long total) {}
    }

    public static void run(Context context, Callback cb) {
        final Context feedContext = Prefs.captureFeed(context);
        if (Prefs.isDemo(feedContext) && Prefs.builtInDemo(feedContext)) {
            cb.onDone(true, "Built-in demo, offline");
            return;
        }
        final String feedUrl = effectiveFeedUrl(feedContext);
        if (feedUrl.isEmpty()) { // canonicalFeedUrl answers "" rather than null
            Prefs.saveStatus(context, "sync failed: feed URL not configured");
            cb.onDone(false, "feed URL not configured");
            return;
        }
        if (!isAcceptedFeedAddress(feedUrl)) {
            // Saved before 0.5.28 or typed by hand: an address that is not https cannot
            // be fetched safely, so say so instead of loading it.
            Prefs.saveStatus(context, "sync failed: feed address must be https");
            cb.onDone(false, "the feed address must be an https address");
            return;
        }
        final String feedHost = hostOf(feedUrl);
        final boolean staticFeed = isStaticFeed(feedUrl);
        Handler main = new Handler(Looper.getMainLooper());
        main.post(() -> {
            final boolean[] finished = {false};
            final String[] found = {null};
            WebView web = new WebView(context);
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setCacheMode(WebSettings.LOAD_NO_CACHE);
            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(true);
            cm.setAcceptThirdPartyCookies(web, false);
            web.clearCache(true);

            Runnable timeout = () -> finish(web, finished, found, feedContext, cb, "timed out");
            main.postDelayed(timeout, TIMEOUT_MS);
            final boolean[] settleScheduled = {false};

            web.setWebChromeClient(new android.webkit.WebChromeClient() {
                @Override
                public void onProgressChanged(WebView view, int newProgress) {
                    cb.onProgress("page", newProgress, 100);
                }
            });
            web.setWebViewClient(new WebViewClient() {
                @Override
                public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                    String url = req.getUrl().toString();
                    if (!expectedHost(feedHost, req.getUrl().getHost())) {
                        // block third-party subresources (analytics beacons etc.)
                        return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                    }
                    if (!"GET".equals(req.getMethod())) return null;
                    if (staticFeed && url.equals(feedUrl)) {
                        // A plain payload file: the body is the feed, so the bytes we
                        // fetch here are the ones the scan below looks for. Fetching it
                        // ourselves keeps redirects, the byte cap and the ETag reuse
                        // identical to the Files path.
                        return fetchOrLetTheWebView(url, feedContext, feedHost, cm, found, main, cb, finished);
                    }
                    if (!url.contains("instinctusercontent.com")) return null; // let WebView handle viewer/nav
                    return fetchOrLetTheWebView(url, feedContext, feedHost, cm, found, main, cb, finished);
                }
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                    // Never leave the origins this feed is allowed to touch.
                    return !expectedHost(feedHost, req.getUrl().getHost());
                }
                @Override
                public void onPageFinished(WebView view, String url) {
                    // subresources (the payload bundle) can still be in flight; allow a real window
                    main.postDelayed(() -> finish(view, finished, found, feedContext, cb, "payload not found on page"), 15000);
                }
            });
            web.loadUrl(feedUrl);
        });
    }

    private static final int MAX_BODY = 4 * 1024 * 1024;

    /** Fetch one subresource here, or answer null so the WebView fetches it itself. */
    static WebResourceResponse fetchOrLetTheWebView(String url, Context context, String feedHost,
                                                            CookieManager cm, String[] found, Handler main,
                                                            Callback cb, boolean[] finished) {
        try {
            return fetch(context, url, feedHost, cm, found, main, cb, finished);
        } catch (Exception e) {
            return null; // a subresource we cannot read is not a reason to fail the sync
        }
    }

    static boolean expectedHost(String feedHost, String host) {
        // The feed's own host, plus the Files origins: api.instinct.com is part of the
        // Files viewer's own flow (the public page mints its content lease there), and
        // blocking it leaves the page without content - that was the v0.1 "payload not
        // found on page" bug. Nothing else is fetched or navigated to.
        return (host != null && host.equalsIgnoreCase(feedHost))
                || FILES_HOST.equals(host) || "api.instinct.com".equals(host)
                || (host != null && host.endsWith(".instinctusercontent.com"));
    }

    static WebResourceResponse fetch(Context context, String url, String feedHost, CookieManager cm,
                                             String[] found, Handler main, Callback cb,
                                             boolean[] finished) throws Exception {
        String current = url;
        HttpURLConnection conn = null;
        boolean redirecting = false;
        for (int hops = 0; hops < 4; hops++) {
            conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            conn.setInstanceFollowRedirects(false);
            // identity: byte counts and Content-Length must mean the same thing
            conn.setRequestProperty("Accept-Encoding", "identity");
            String cookie = cm.getCookie(current);
            if (cookie != null) conn.setRequestProperty("Cookie", cookie);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) InstinctWidget/0.4");
            // Ask "still the same?" only for the address we already hold bytes
            // for, and only with the validator the host itself gave.
            String cachedEtag = FetchCache.etag(context, url);
            if (!cachedEtag.isEmpty()) conn.setRequestProperty("If-None-Match", cachedEtag);
            conn.connect();
            int hopCode = conn.getResponseCode();
            List<String> hopCookies = conn.getHeaderFields().get("Set-Cookie");
            if (hopCookies != null) for (String sc : hopCookies) cm.setCookie(current, sc);
            // 304 sits in the 3xx range but it is not a redirect: it is the host
            // saying "the bytes you hold are still current", which is answered
            // from the cache below. Treating it as a redirect refused every
            // conditional request, so the reuse never worked.
            if (hopCode >= 300 && hopCode < 400 && hopCode != HttpURLConnection.HTTP_NOT_MODIFIED) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) return null;
                String next = new URL(new URL(current), loc).toString();
                if (!expectedHost(feedHost, new URL(next).getHost())) return null; // refuse to follow off-origin
                current = next;
                redirecting = true;
                continue;
            }
            redirecting = false;
            break;
        }
        if (redirecting) {
            // The hop budget ran out on a redirect. The last connection was
            // already disconnected, so there is nothing left to read: refuse.
            return null;
        }
        Map<String, List<String>> headers = conn.getHeaderFields();
        List<String> setCookies = conn.getHeaderFields().get("Set-Cookie");
        if (setCookies != null) for (String sc : setCookies) cm.setCookie(url, sc);
        int code = conn.getResponseCode();
        if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
            // Unchanged since the bytes we already hold: serve those to the page
            // and reuse the payload instead of downloading the feed again. With
            // nothing cached to fall back on, let the WebView fetch it itself.
            byte[] cachedBody = FetchCache.body(context, url);
            String cachedPayload = FetchCache.payload(context, url);
            if (cachedBody == null || cachedPayload == null) return null;
            if (found[0] == null) found[0] = cachedPayload;
            String cachedMime = "application/octet-stream";
            String cachedCt = conn.getContentType();
            if (cachedCt != null) {
                int semi = cachedCt.indexOf(';');
                cachedMime = semi > 0 ? cachedCt.substring(0, semi).trim() : cachedCt.trim();
            }
            return new WebResourceResponse(cachedMime, "utf-8", 200, "OK",
                    java.util.Collections.singletonMap("Content-Type", cachedMime),
                    new ByteArrayInputStream(cachedBody));
        }
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (in == null) return null;
        final long declaredBody = conn.getContentLengthLong(); // -1 when the server gives none
        // Coalesced progress: the 8 KiB read loop would otherwise flood the main
        // handler with hundreds of posts. At most one queued runnable carries the
        // newest values; events after finish() are dropped (finished guard), so a
        // late byte count can never overwrite the terminal state.
        final long[] latest = {0, declaredBody};
        final boolean[] queued = {false};
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) != -1) {
            buf.write(chunk, 0, n);
            if (buf.size() > MAX_BODY) { in.close(); return null; }
            if (main != null && cb != null) {
                synchronized (latest) { latest[0] = buf.size(); }
                boolean schedule;
                synchronized (queued) { schedule = !queued[0]; if (schedule) queued[0] = true; }
                if (schedule) main.post(() -> {
                    long soFar;
                    synchronized (latest) { soFar = latest[0]; }
                    synchronized (queued) { queued[0] = false; }
                    if (!finished[0]) cb.onProgress("data", soFar, declaredBody);
                });
            }
        }
        in.close();
        byte[] body = buf.toByteArray();
        boolean tookPayload = false;
        if (found[0] == null) {
            String payload = payloadIn(new String(body, "ISO-8859-1"));
            if (payload != null) {
                found[0] = payload;
                tookPayload = !"AWAITING".equals(payload);
            }
        }
        if (tookPayload) {
            // Remember what carried the payload, with the host's own validator,
            // so the next sync can be answered with a 304 and these bytes.
            FetchCache.save(context, url, conn.getHeaderField("ETag"), body, found[0]);
        }
        String mime = "application/octet-stream";
        String ct = conn.getContentType();
        if (ct != null) {
            int semi = ct.indexOf(';');
            mime = semi > 0 ? ct.substring(0, semi).trim() : ct.trim();
        }
        WebResourceResponse res = new WebResourceResponse(mime, "utf-8", code,
                // getHeaderFields() answers an empty map rather than null, so only
                // the content type needs a fallback here.
                code == 200 ? "OK" : "ERR",
                new java.util.HashMap<>(java.util.Collections.singletonMap("Content-Type", ct == null ? mime : ct)),
                new ByteArrayInputStream(body));
        cm.flush();
        return res;
    }

    static void finish(WebView web, boolean[] finished, String[] found, Context context, Callback cb, String notFoundMsg) {
        if (finished[0]) return;
        finished[0] = true;
        web.stopLoading();
        web.destroy();
        if (!Prefs.isCurrentFeed(context)) { cb.onDone(false, "feed mode changed; old response ignored"); return; }
        String payload = found[0];
        if ("AWAITING".equals(payload)) {
            Prefs.saveCheckFailure(context, "not published yet");
            Prefs.saveStatus(context, "waiting for your list to be published");
            cb.onDone(false, "Your encrypted list has not been published yet");
            return;
        }
        if (payload == null) {
            Prefs.saveCheckFailure(context, notFoundMsg);
            Prefs.saveStatus(context, "sync failed: " + notFoundMsg);
            cb.onDone(false, notFoundMsg);
            return;
        }
        try {
            String priv = Prefs.privateKey(context);
            if (priv == null) { cb.onDone(false, "not paired yet"); return; }
            String json = Crypto.decrypt(payload, Crypto.decodePrivate(priv));
            if (Prefs.isDemo(context) && !DemoFeed.isSynthetic(json)) {
                Prefs.saveCheckFailure(context, "not a labeled synthetic demo feed");
                Prefs.saveStatus(context, "demo refused: choose a labeled synthetic feed");
                cb.onDone(false, "Demo feed refused: synthetic labels are missing");
                return;
            }
            String genAt = FeedParser.parse(json).generatedAt;
            switch (Freshness.compare(genAt, Prefs.feedGen(context))) {
                case SAME:
                    Prefs.saveCheck(context);
                    Prefs.saveStatus(context, "already up to date");
                    cb.onDone(true, "already up to date");
                    return;
                case OLDER:
                    Prefs.saveCheckFailure(context, "source looks older");
                    Prefs.saveStatus(context, "sync skipped: source looks older than this phone's list");
                    cb.onDone(false, "the published list is older than the one on this phone");
                    return;
                default:
                    break;
            }
            Prefs.saveFeed(context, json, genAt);
            Prefs.saveCheck(context);
            Prefs.saveStatus(context, "synced just now");
            cb.onDone(true, "synced");
        } catch (Exception e) {
            Prefs.saveCheckFailure(context, "decrypt failed: " + e.getClass().getSimpleName());
            Prefs.saveStatus(context, "sync failed: " + e.getClass().getSimpleName());
            cb.onDone(false, "could not decrypt feed (paired with the right key?)");
        }
    }
}
