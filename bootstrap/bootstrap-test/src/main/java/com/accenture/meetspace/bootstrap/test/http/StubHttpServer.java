package com.accenture.meetspace.bootstrap.test.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

public final class StubHttpServer implements AutoCloseable {

    public record Request(String method, String path, String query, String authorization, String body) {
    }

    private record Response(int status, String body, Duration delay) {
    }

    private static final Response NOT_STUBBED = new Response(404, "", Duration.ZERO);

    private final HttpServer server;
    private final Map<String, Deque<Response>> responses = new ConcurrentHashMap<>();
    private final List<Request> requests = new CopyOnWriteArrayList<>();

    public StubHttpServer() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::handle);
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void respond(String method, String path, int status, String body) {
        respondInTurn(method, path, new Response(status, body, Duration.ZERO));
    }

    public void respondLate(String method, String path, Duration delay, int status, String body) {
        respondInTurn(method, path, new Response(status, body, delay));
    }

    public List<Request> requests(String method, String path) {
        return requests.stream()
                .filter(request -> request.method().equals(method) && request.path().equals(path))
                .toList();
    }

    public void reset() {
        responses.clear();
        requests.clear();
    }

    private void respondInTurn(String method, String path, Response response) {
        responses.computeIfAbsent(method + " " + path, key -> new ArrayDeque<>()).add(response);
    }

    private Response next(String key) {
        var queue = responses.get(key);
        if (queue == null || queue.isEmpty()) {
            return NOT_STUBBED;
        }
        synchronized (queue) {
            return queue.size() > 1 ? queue.poll() : queue.peek();
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            var method = exchange.getRequestMethod();
            var path = exchange.getRequestURI().getPath();
            requests.add(new Request(method, path, exchange.getRequestURI().getRawQuery(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            var response = next(method + " " + path);
            if (!response.delay().isZero()) {
                Thread.sleep(response.delay());
            }
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            var body = response.body().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(response.status(), body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                exchange.getResponseBody().write(body);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
