package com.vanipy.tindak;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A real HTTP server on the loopback address, for the tests that need one.
 *
 * The feed fetch is the part of the sync a phone does over a network, so the
 * tests drive it over a socket instead of a stub: redirects, ETag/304 reuse,
 * cookies, error streams, a body with no declared length and the byte cap all
 * behave as they would against a real host. Android's test runtime has no HTTP
 * server of its own, so this one is a few dozen lines of HTTP/1.1 and nothing
 * more: one request per connection, which is what the client is told.
 */
final class FakeFeedServer implements Closeable {
    interface Handler {
        Reply handle(Request request);
    }

    static final class Request {
        final String method;
        final String path;
        final Map<String, String> headers;

        Request(String method, String path, Map<String, String> headers) {
            this.method = method;
            this.path = path;
            this.headers = headers;
        }

        String header(String name) {
            return headers.get(name.toLowerCase(Locale.ROOT));
        }
    }

    static final class Reply {
        final int code;
        final String contentType;
        final byte[] body;
        final Map<String, String> headers;
        final boolean chunked;

        private Reply(int code, String contentType, byte[] body, Map<String, String> headers, boolean chunked) {
            this.code = code;
            this.contentType = contentType;
            this.body = body;
            this.headers = headers;
            this.chunked = chunked;
        }
    }

    /** A reply with a declared length. */
    static Reply reply(int code, String contentType, String body, Map<String, String> headers) {
        return reply(code, contentType, body == null ? null : body.getBytes(StandardCharsets.UTF_8), headers);
    }

    /** A reply with a declared length. */
    static Reply reply(int code, String contentType, byte[] body, Map<String, String> headers) {
        return new Reply(code, contentType, body, headers, false);
    }

    /** A reply that promises no length, the way a streamed response arrives. */
    static Reply chunked(int code, String contentType, byte[] body) {
        return new Reply(code, contentType, body, Collections.emptyMap(), true);
    }

    private final ServerSocket socket;
    private final List<Request> requests = Collections.synchronizedList(new ArrayList<>());
    private volatile Handler handler = request -> reply(200, "text/plain", "", Collections.emptyMap());

    FakeFeedServer() throws IOException {
        socket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread thread = new Thread(this::loop, "fake-feed-server");
        thread.setDaemon(true);
        thread.start();
    }

    String base() {
        return "http://127.0.0.1:" + socket.getLocalPort();
    }

    void handle(Handler next) {
        handler = next;
    }

    List<Request> requests() {
        return new ArrayList<>(requests);
    }

    /** Every If-None-Match the client sent, in order, or "" when it sent none. */
    List<String> ifNoneMatch() {
        List<String> seen = new ArrayList<>();
        for (Request r : requests()) seen.add(String.valueOf(r.header("If-None-Match")));
        return seen;
    }

    /** Every Cookie the client sent, in order, or "" when it sent none. */
    List<String> cookies() {
        List<String> seen = new ArrayList<>();
        for (Request r : requests()) seen.add(String.valueOf(r.header("Cookie")));
        return seen;
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }

    private void loop() {
        while (!socket.isClosed()) {
            try (Socket s = socket.accept()) {
                Request request = read(s.getInputStream());
                if (request == null) continue;
                requests.add(request);
                write(s.getOutputStream(), handler.handle(request));
            } catch (IOException closedOrBrokenPipe) {
                // the client hung up (the byte-cap test does this on purpose)
            }
        }
    }

    private static Request read(InputStream in) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            head.write(b);
            byte[] tail = head.toByteArray();
            int n = tail.length;
            if (n >= 4 && tail[n - 4] == '\r' && tail[n - 3] == '\n' && tail[n - 2] == '\r' && tail[n - 1] == '\n') {
                break;
            }
        }
        String[] lines = head.toString(StandardCharsets.ISO_8859_1.name()).split("\r\n");
        if (lines.length == 0 || lines[0].isEmpty()) return null;
        String[] start = lines[0].split(" ");
        Map<String, String> headers = new LinkedHashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon > 0) {
                headers.put(lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT),
                        lines[i].substring(colon + 1).trim());
            }
        }
        return new Request(start[0], start.length > 1 ? start[1] : "/", headers);
    }

    private static void write(OutputStream out, Reply reply) throws IOException {
        StringBuilder head = new StringBuilder();
        head.append("HTTP/1.1 ").append(reply.code).append(' ').append(reason(reply.code)).append("\r\n");
        if (reply.contentType != null) head.append("Content-Type: ").append(reply.contentType).append("\r\n");
        for (Map.Entry<String, String> e : reply.headers.entrySet()) {
            head.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
        }
        if (reply.chunked) {
            head.append("Transfer-Encoding: chunked\r\n");
        } else {
            head.append("Content-Length: ").append(reply.body == null ? 0 : reply.body.length).append("\r\n");
        }
        head.append("Connection: close\r\n\r\n");
        out.write(head.toString().getBytes(StandardCharsets.ISO_8859_1));
        if (reply.body != null && reply.body.length > 0) {
            if (reply.chunked) {
                out.write((Integer.toHexString(reply.body.length) + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
                out.write(reply.body);
                out.write("\r\n0\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
            } else {
                out.write(reply.body);
            }
        } else if (reply.chunked) {
            out.write("0\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
        }
        out.flush();
    }

    private static String reason(int code) {
        switch (code) {
            case 200: return "OK";
            case 302: return "Found";
            case 304: return "Not Modified";
            case 404: return "Not Found";
            case 500: return "Internal Server Error";
            default: return "Status";
        }
    }
}
