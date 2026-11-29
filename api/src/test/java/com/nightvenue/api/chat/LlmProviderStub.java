package com.nightvenue.api.chat;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class LlmProviderStub implements AutoCloseable {

    private final HttpServer server;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();

    private volatile int status = 200;
    private volatile byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
    private volatile boolean chunked;
    private volatile String redirectLocation;
    private volatile long delayHeadersMs;
    private volatile long delayBodyMs;

    LlmProviderStub() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.server.setExecutor(executor);
        this.server.createContext("/", this::handle);
        this.server.start();
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void respond(int status, String body) {
        this.status = status;
        this.body = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        this.chunked = false;
        this.redirectLocation = null;
    }

    void respondRedirect(int status, String location) {
        this.status = status;
        this.redirectLocation = location;
        this.chunked = false;
    }

    void respondChunked(int status, byte[] body) {
        this.status = status;
        this.body = body == null ? new byte[0] : body;
        this.chunked = true;
        this.redirectLocation = null;
    }

    void delayHeaders(long ms) {
        this.delayHeadersMs = ms;
    }

    void delayBody(long ms) {
        this.delayBodyMs = ms;
    }

    List<RecordedRequest> requests() {
        return List.copyOf(requests);
    }

    int requestCount() {
        return requests.size();
    }

    RecordedRequest lastRequest() {
        return requests.get(requests.size() - 1);
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> headersLower = toLowerCaseFirstValues(exchange.getRequestHeaders());
        requests.add(new RecordedRequest(
                exchange.getRequestMethod(),
                exchange.getRequestURI().toString(),
                headersLower,
                requestBody));

        try {
            long headerDelay = this.delayHeadersMs;
            if (headerDelay > 0) {
                Thread.sleep(headerDelay);
            }

            String redirect = this.redirectLocation;
            if (redirect != null) {
                exchange.getResponseHeaders().set("Location", redirect);
                exchange.sendResponseHeaders(this.status, -1);
                exchange.close();
                return;
            }

            byte[] payload = this.body;
            int currentStatus = this.status;
            boolean useChunked = this.chunked;
            long bodyDelay = this.delayBodyMs;

            exchange.getResponseHeaders().set("Content-Type", "application/json");
            if (useChunked) {
                exchange.sendResponseHeaders(currentStatus, 0);
                try (OutputStream output = exchange.getResponseBody()) {
                    output.flush();
                    if (bodyDelay > 0) {
                        Thread.sleep(bodyDelay);
                    }
                    output.write(payload);
                }
            } else if (payload.length == 0) {
                exchange.sendResponseHeaders(currentStatus, -1);
                exchange.close();
            } else {
                exchange.sendResponseHeaders(currentStatus, payload.length);
                try (OutputStream output = exchange.getResponseBody()) {
                    output.flush();
                    if (bodyDelay > 0) {
                        Thread.sleep(bodyDelay);
                    }
                    output.write(payload);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            exchange.close();
        } catch (IOException e) {
            exchange.close();
        }
    }

    private static Map<String, String> toLowerCaseFirstValues(Headers headers) {
        Map<String, String> map = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().isEmpty()) {
                map.putIfAbsent(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue().get(0));
            }
        }
        return Map.copyOf(map);
    }

    record RecordedRequest(String method, String path, Map<String, String> headersLowerCased, String body) {
        String header(String name) {
            return headersLowerCased.get(name.toLowerCase(Locale.ROOT));
        }
    }
}
