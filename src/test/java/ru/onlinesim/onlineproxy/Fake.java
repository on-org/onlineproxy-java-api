package ru.onlinesim.onlineproxy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Fake transport: answers canned replies in order and records every request. */
final class Fake implements Transport {
    final List<Request> calls = new ArrayList<>();
    private final Deque<Object> replies = new ArrayDeque<>();
    final OnlineProxy client;

    private Fake(Consumer<OnlineProxy.Builder> options) {
        OnlineProxy.Builder b = OnlineProxy.builder()
                .apiKey("test-key")
                .baseUrl("https://api.test/api/")
                .transport(this);
        options.accept(b);
        client = b.build();
    }

    static Fake client() {
        return new Fake(b -> {});
    }

    static Fake client(Consumer<OnlineProxy.Builder> options) {
        return new Fake(options);
    }

    /** Queue a JSON reply with status 200. */
    Fake json(String json) {
        return reply(200, json);
    }

    Fake reply(int status, String body) {
        return reply(status, body, Map.of());
    }

    Fake reply(int status, String body, Map<String, String> headers) {
        replies.add(new Response(status, headers, body == null ? null : body.getBytes(StandardCharsets.UTF_8)));
        return this;
    }

    Fake reply(Response response) {
        replies.add(response);
        return this;
    }

    /** Queue a transport failure. */
    Fake fail(IOException error) {
        replies.add(error);
        return this;
    }

    @Override
    public Response send(Request request) throws IOException {
        calls.add(request);
        Object reply = replies.poll();
        if (reply == null) throw new AssertionError("unexpected request " + request.uri());
        if (reply instanceof IOException) throw (IOException) reply;
        return (Response) reply;
    }

    /** The only request made. */
    Request last() {
        assertEquals(1, calls.size(), "number of requests");
        return calls.get(0);
    }

    Request call(int i) {
        return calls.get(i);
    }

    /** Path of a request relative to the fake base {@code https://api.test/api/}. */
    static String path(Request request) {
        return request.uri().getRawPath().replaceFirst("^/api/", "");
    }

    /** Query of a request as {@code key=value} strings in order (repeated keys stay), decoded. */
    static List<String> query(Request request) {
        List<String> out = new ArrayList<>();
        String raw = request.uri().getRawQuery();
        if (raw == null) return out;
        for (String pair : raw.split("&")) {
            String[] kv = pair.split("=", 2);
            out.add(decode(kv[0]) + "=" + decode(kv[1]));
        }
        return out;
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    /** The JSON body of a request, {@code null} without one. */
    static JsonElement body(Request request) {
        return request.body() == null ? null : JsonParser.parseString(request.body());
    }

    static JsonElement parse(String json) {
        return JsonParser.parseString(json);
    }

    static String fixture(String name) {
        try (InputStream in = Fake.class.getResourceAsStream("/fixtures/" + name + ".json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
