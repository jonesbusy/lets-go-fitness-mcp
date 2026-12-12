package io.github.jonesbusy.letsgo.mcp;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Serves captured page-data fixtures per club slug (preverenges, nyon, lausanne-flon, and morges with its schedule
 * and nearby clubs only). Other slugs answer 404.
 * Tests can override a slug with a fixed status and body.
 */
final class LocalSite implements AutoCloseable {

    static final List<String> SLUGS = List.of("preverenges", "nyon", "lausanne-flon", "morges");

    record Canned(int status, String body) {}

    private final HttpServer server;
    private final Map<String, Canned> overrides = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> hits = new ConcurrentHashMap<>();

    LocalSite() throws IOException {
        Map<String, byte[]> fixtures = new ConcurrentHashMap<>();
        for (String slug : SLUGS) {
            try (InputStream in = LocalSite.class.getResourceAsStream("/" + slug + ".json")) {
                fixtures.put(slug, in.readAllBytes());
            }
        }
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/page-data/fr/club/", ex -> {
            String path = ex.getRequestURI().getPath();
            String slug = path.substring("/page-data/fr/club/".length()).replace("/page-data.json", "");
            hits.computeIfAbsent(slug, k -> new AtomicInteger()).incrementAndGet();
            Canned o = overrides.get(slug);
            int status = o != null ? o.status() : fixtures.containsKey(slug) ? 200 : 404;
            byte[] body = o != null ? o.body().getBytes() : fixtures.getOrDefault(slug, new byte[0]);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                ex.getResponseBody().write(body);
            }
            ex.close();
        });
        server.start();
    }

    void override(String slug, int status, String body) {
        overrides.put(slug, new Canned(status, body));
    }

    void reset() {
        overrides.clear();
        hits.clear();
    }

    int hits(String slug) {
        AtomicInteger n = hits.get(slug);
        return n == null ? 0 : n.get();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
