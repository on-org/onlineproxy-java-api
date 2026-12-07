package ru.onlinesim.onlineproxy.mock;

import static ru.onlinesim.onlineproxy.mock.MockState.FINGERPRINTS;
import static ru.onlinesim.onlineproxy.mock.MockState.MOCK_USER_ID;
import static ru.onlinesim.onlineproxy.mock.MockState.PERIODS;
import static ru.onlinesim.onlineproxy.mock.MockState.fromCents;
import static ru.onlinesim.onlineproxy.mock.MockState.iso;
import static ru.onlinesim.onlineproxy.mock.MockState.toCents;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The mock's routes: method + path (relative to {@code /api/}) → handler. A handler gets the state, the request and
 * the path parameters and returns the HTTP answer the real backend would send. Shapes follow {@code openapi/*.yml}
 * and the live captures; behaviour follows the SDK conventions' "Backend facts". Auth, queued failures and unknown
 * routes are the transport's job ({@link MockOnlineProxy}), not the handlers'.
 */
final class Handlers {
    private Handlers() {}

    /** An HTTP answer: a JSON body, a text body (vpn-config) or none (204). */
    static final class Reply {
        final int status;
        final JsonElement json;
        final String text;
        final Map<String, String> headers;

        Reply(int status, JsonElement json, String text, Map<String, String> headers) {
            this.status = status;
            this.json = json;
            this.text = text;
            this.headers = headers;
        }
    }

    @FunctionalInterface
    interface Handler {
        Reply handle(MockState state, MockRequest req, long[] params);
    }

    static final class Route {
        final Set<String> methods;
        final Pattern pattern;
        final Handler handler;
        /** Answers without a bearer token. */
        final boolean isPublic;

        Route(Set<String> methods, String pattern, Handler handler, boolean isPublic) {
            this.methods = methods;
            this.pattern = Pattern.compile(pattern);
            this.handler = handler;
            this.isPublic = isPublic;
        }
    }

    private static final List<String> LIST_KEYS =
            List.of("geo_country", "geo_region", "geo_city", "geo_operator", "type", "protocol");
    private static final List<Integer> CITY_FREQS = List.of(0, 2, 8, 12, 24);
    private static final List<Integer> COUNT_1_10 = List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
    private static final List<Integer> COUNT_2_10 = List.of(2, 3, 4, 5, 6, 7, 8, 9, 10);
    private static final List<String> BOOL_TRUE = List.of("1", "true", "on", "yes");
    private static final List<String> BOOL_ANY = List.of("1", "true", "on", "yes", "0", "false", "off", "no");
    private static final List<String> DEFERRED_STATUSES =
            List.of("new", "pending", "success", "missing", "low_balance", "failed", "expired");
    private static final long MIN_PRICE = 30;
    private static final int FEE_PERCENT = 30;
    private static final int PER_PAGE = 15;
    private static final int MAX_SUBSCRIPTIONS = 25;
    private static final String SITE = "https://onlineproxy.io/api/";
    private static final Pattern INT = Pattern.compile("^-?\\d{1,9}$");
    private static final Pattern PRICE = Pattern.compile("^\\d+(\\.\\d{1,2})?$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+$");
    private static final Pattern ZONE = Pattern.compile("([zZ]|[+-]\\d{2}:?\\d{2})$");

    // ----- replies -----

    static Reply ok(JsonElement json) {
        return ok(json, 200);
    }

    static Reply ok(JsonElement json, int status) {
        return new Reply(status, json, null, Map.of());
    }

    static Reply fail(int status, String message) {
        return fail(status, message, Map.of());
    }

    static Reply fail(int status, String message, Map<String, String> headers) {
        return new Reply(status, obj("message", message), null, headers);
    }

    static Reply notFound(String model) {
        return fail(404, model + " not found.");
    }

    /** 422 in Laravel's shape: {@code message} is the first error plus "(and N more errors)". */
    static Reply invalid(Map<String, List<String>> errors) {
        List<String> all = errors.values().stream().flatMap(Collection::stream).collect(Collectors.toList());
        int more = all.size() - 1;
        String message = more > 0
                ? all.get(0) + " (and " + more + " more error" + (more > 1 ? "s" : "") + ")"
                : all.isEmpty() ? "The given data was invalid." : all.get(0);
        JsonObject e = new JsonObject();
        errors.forEach((k, v) -> e.add(k, array(v)));
        return new Reply(422, obj("message", message, "errors", e), null, Map.of());
    }

    static Reply invalid(String field, String message) {
        return invalid(Map.of(field, List.of(message)));
    }

    /** 429 for a per-proxy cooldown: remaining seconds in the message and {@code Retry-After}. */
    private static Reply cooldown(MockState state, Long last, long window) {
        if (last == null || state.now - last >= window) return null;
        long left = window - (state.now - last);
        return fail(
                429,
                "Too many attempts. Try again in " + left + " seconds.",
                Map.of("Retry-After", String.valueOf(left)));
    }

    /** Default body of a status queued by {@code failNext} without a body. */
    static JsonElement defaultBody(int status) {
        if (status == 422) return obj("message", "The given data was invalid.", "errors", new JsonObject());
        if (status >= 200 && status < 300) return new JsonObject();
        String message;
        switch (status) {
            case 400:
                message = "Bad Request";
                break;
            case 401:
                message = "Unauthenticated.";
                break;
            case 403:
                message = "This action is unauthorized.";
                break;
            case 404:
                message = "Order not found.";
                break;
            case 429:
                message = "Too Many Attempts.";
                break;
            case 456:
                message = "Banned";
                break;
            case 500:
                message = "Server Error";
                break;
            default:
                message = "Error";
        }
        return obj("message", message);
    }

    // ----- JSON building -----

    /** JSON object from key/value pairs: strings, numbers, booleans, {@code null}, JSON elements, lists. */
    static JsonObject obj(Object... kv) {
        JsonObject o = new JsonObject();
        for (int i = 0; i < kv.length; i += 2) o.add((String) kv[i], element(kv[i + 1]));
        return o;
    }

    private static JsonElement element(Object v) {
        if (v == null) return JsonNull.INSTANCE;
        if (v instanceof JsonElement) return (JsonElement) v;
        if (v instanceof String) return new JsonPrimitive((String) v);
        if (v instanceof Number) return new JsonPrimitive((Number) v);
        if (v instanceof Boolean) return new JsonPrimitive((Boolean) v);
        if (v instanceof Collection) return array((Collection<?>) v);
        throw new IllegalArgumentException("not a JSON value: " + v);
    }

    private static JsonArray array(Collection<?> values) {
        JsonArray a = new JsonArray();
        values.forEach(v -> a.add(element(v)));
        return a;
    }

    // ----- request reading -----

    /** Wire filters, as in request bodies ({@code geo_country}, …, {@code city_rotation}). */
    private static final class Filter {
        final Map<String, List<String>> lists = new LinkedHashMap<>();
        Boolean cityRotation;

        boolean has(String key, String value) {
            List<String> list = lists.get(key);
            return list == null || list.isEmpty() || list.contains(value);
        }
    }

    /** The JSON body as an object; empty for none or a non-object. */
    static JsonObject bodyOf(MockRequest req) {
        if (req.body() == null) return new JsonObject();
        try {
            JsonElement e = JsonParser.parseString(req.body());
            return e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
        } catch (JsonParseException e) {
            return new JsonObject();
        }
    }

    /** A query value as a JSON string (or {@code null}), so query and body values share the validators. */
    private static JsonElement q(MockRequest req, String key) {
        String v = req.query(key);
        return v == null ? null : new JsonPrimitive(v);
    }

    private static boolean absent(JsonElement v) {
        return v == null || v.isJsonNull() || (isString(v) && v.getAsString().isEmpty());
    }

    private static boolean isString(JsonElement v) {
        return v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isString();
    }

    private static boolean isBoolean(JsonElement v) {
        return v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean();
    }

    private static Filter queryFilter(MockRequest req, String prefix) {
        Filter f = new Filter();
        for (String k : LIST_KEYS) {
            List<String> values = req.query().get((prefix.isEmpty() ? k : prefix + "[" + k + "]") + "[]");
            if (values != null && !values.isEmpty()) f.lists.put(k, values);
        }
        return f;
    }

    /** {@code filters} of a JSON body: 422 errors when a list is not an array of strings. */
    private static Filter bodyFilter(JsonObject body, Map<String, List<String>> errors) {
        Filter f = new Filter();
        JsonElement raw = body.get("filters");
        if (raw == null || raw.isJsonNull()) return f;
        if (!raw.isJsonObject()) {
            errors.put("filters", List.of("The filters field must be an array."));
            return f;
        }
        JsonObject o = raw.getAsJsonObject();
        for (String k : LIST_KEYS) {
            JsonElement v = o.get(k);
            if (v == null || v.isJsonNull()) continue;
            List<String> values = new ArrayList<>();
            boolean ok = v.isJsonArray();
            if (ok) {
                for (JsonElement x : v.getAsJsonArray()) {
                    if (!isString(x)) ok = false;
                    else values.add(x.getAsString());
                }
            }
            if (!ok) errors.put("filters." + k, List.of("The filters." + k + " field must be an array."));
            else if (!values.isEmpty()) f.lists.put(k, values);
        }
        JsonElement rotation = o.get("city_rotation");
        if (rotation != null) {
            if (isBoolean(rotation)) f.cityRotation = rotation.getAsBoolean();
            else if (rotation.isJsonPrimitive() && BOOL_ANY.contains(rotation.getAsString()))
                f.cityRotation = BOOL_TRUE.contains(rotation.getAsString());
            else errors.put("filters.city_rotation", List.of("The filters.city_rotation field must be true or false."));
        }
        return f;
    }

    /** Laravel's {@code integer} rule: a JSON integer or an integer string; {@code null} otherwise. */
    private static Integer asInt(JsonElement v) {
        if (v == null || !v.isJsonPrimitive()) return null;
        JsonPrimitive p = v.getAsJsonPrimitive();
        if (p.isNumber()) {
            double d = p.getAsDouble();
            return d == Math.rint(d) && Math.abs(d) < 1e9 ? (int) d : null;
        }
        return p.isString() && INT.matcher(p.getAsString()).matches() ? Integer.valueOf(p.getAsString()) : null;
    }

    /** Laravel's {@code integer} + {@code in} rules. */
    private static Integer intIn(JsonElement v, List<Integer> allowed) {
        Integer n = asInt(v);
        return n != null && allowed.contains(n) ? n : null;
    }

    /** A money string from the body (a JSON number is rejected) or the query: positive, ≤ 999999.99, cents. */
    private static long price(JsonElement v, Map<String, List<String>> errors) {
        if (absent(v)) {
            errors.put("price", List.of("The price field is required."));
            return 0;
        }
        Long cents = isString(v) && PRICE.matcher(v.getAsString()).matches() ? toCents(v.getAsString()) : null;
        if (cents == null || cents <= 0 || cents > 99_999_999) {
            errors.put("price", List.of("The price field format is invalid."));
            return 0;
        }
        return cents;
    }

    private static Integer period(JsonElement v, Map<String, List<String>> errors, boolean required) {
        if (absent(v)) {
            if (required) errors.put("period", List.of("The period field is required."));
            return null;
        }
        Integer p = intIn(v, PERIODS);
        if (p == null) errors.put("period", List.of("The selected period is invalid."));
        return p;
    }

    // ----- catalog -----

    private static boolean matches(MockOffer offer, Filter f) {
        List<String> protocols = f.lists.get("protocol");
        return f.has("geo_country", offer.country())
                && f.has("geo_region", offer.region())
                && f.has("geo_city", offer.city())
                && f.has("geo_operator", offer.operator())
                && f.has("type", offer.type())
                && (protocols == null || offer.protocol().stream().anyMatch(protocols::contains))
                && (f.cityRotation == null || !f.cityRotation || offer.cityRotation());
    }

    private static List<MockOffer> inStock(MockState state, Filter f) {
        return state.offers.stream().filter(o -> o.stock > 0 && matches(o, f)).collect(Collectors.toList());
    }

    private static Long offerPrice(MockOffer offer, int period) {
        return toCents(offer.prices().get(period));
    }

    /** Minimum price of {@code period} among {@code offers}, cents; {@code null} when none sells it. */
    private static Long minPrice(List<MockOffer> offers, int period) {
        Long min = null;
        for (MockOffer o : offers) {
            Long c = offerPrice(o, period);
            if (c != null && (min == null || c < min)) min = c;
        }
        return min;
    }

    private static <T> List<T> unique(List<T> values, Function<T, String> key) {
        Set<String> seen = new LinkedHashSet<>();
        List<T> out = new ArrayList<>();
        for (T v : values) if (seen.add(key.apply(v))) out.add(v);
        return out;
    }

    private static List<String> unique(List<String> values) {
        return unique(values, s -> s);
    }

    private static List<String> map(List<MockOffer> offers, Function<MockOffer, String> f) {
        return offers.stream().map(f).collect(Collectors.toList());
    }

    /** The protocol a purchase gets: the first one of the offer the filter allows. */
    private static String pickProtocol(MockOffer offer, Filter f) {
        List<String> allowed = f.lists.get("protocol");
        for (String p : offer.protocol()) if (allowed == null || allowed.contains(p)) return p;
        return offer.protocol().isEmpty() ? "http" : offer.protocol().get(0);
    }

    private static JsonObject saleFilters(Filter f) {
        JsonObject o = new JsonObject();
        for (String k : LIST_KEYS) o.add(k, array(f.lists.getOrDefault(k, List.of())));
        o.addProperty("city_rotation", f.cityRotation != null && f.cityRotation);
        return o;
    }

    // ----- views -----

    private static JsonObject proxyView(MockOrder o) {
        return obj(
                "id", o.id,
                "login", o.login,
                "password", o.password,
                "protocol", o.protocol,
                "host", o.host,
                "port", o.port,
                "geo_country", o.country,
                "geo_city", o.city,
                "geo_operator", o.operator,
                "private", o.type.equals("private"),
                "rotate_ip_url", SITE + "client/v1/rotate?token=" + o.token,
                "rotate_ip_freq", o.rotateIpFreq,
                "rotate_ip_freq_options", null,
                "city_rotation", o.cityRotation,
                "rotate_city_freq", o.rotateCityFreq,
                "start_at", iso(o.startAt),
                "stop_at", iso(o.stopAt));
    }

    private static JsonObject orderView(MockOrder o) {
        long fee = Math.max(MIN_PRICE, Math.round(o.price * FEE_PERCENT / 100.0));
        long rotatedAt = Math.max(
                o.rotatedByTokenAt == null ? -1 : o.rotatedByTokenAt,
                o.rotatedByOrderAt == null ? -1 : o.rotatedByOrderAt);
        return obj(
                "id", o.id,
                "proxy_id", o.proxyId,
                "user_id", MOCK_USER_ID,
                "login", o.login,
                "password", o.password,
                "protocol", o.protocol,
                "host", o.host,
                "port", o.port,
                "ip_version", "IPv4",
                "private", o.type.equals("private"),
                "geo_country", o.country,
                "geo_region", o.region,
                "geo_city", o.city,
                "geo_operator", o.operator,
                "rotate_ip_token", o.token,
                "rotate_ip_freq", o.rotateIpFreq,
                "ip_rotated_at", rotatedAt < 0 ? null : iso(rotatedAt),
                "city_rotation", o.cityRotation,
                "rotate_city_freq", o.rotateCityFreq,
                "city_rotated_at", o.rotatedCityAt == null ? null : iso(o.rotatedCityAt),
                "credentials_changed_at", null,
                "credentials_change_seen_at", null,
                "fingerprint", o.fingerprint,
                "price", fromCents(o.price),
                "fee", fromCents(fee),
                "income", fromCents(o.price - fee),
                "bonus", null,
                "prolong_period", o.prolongPeriod,
                "prolong_status", null,
                "prolong_order_id", null,
                "period", o.period,
                "batch_order_id", o.batchOrderId,
                "stop_at", iso(o.stopAt),
                "created_at", iso(o.startAt),
                "updated_at", iso(o.updatedAt));
    }

    private static JsonObject buyerOrderView(MockOrder o) {
        JsonObject v = orderView(o);
        v.add("proxy", obj("id", o.proxyId, "hostname", null));
        v.add("cashback", JsonNull.INSTANCE);
        v.add("debit_bonus_transaction", JsonNull.INSTANCE);
        v.add("credit_bonus_transaction", JsonNull.INSTANCE);
        return v;
    }

    // ----- client API -----

    private static Reply order(MockState state, MockRequest req) {
        JsonObject body = bodyOf(req);
        Map<String, List<String>> errors = new LinkedHashMap<>();
        Filter f = bodyFilter(body, errors);
        Integer p = period(body.get("period"), errors, true);
        long cents = price(body.get("price"), errors);
        if (!errors.isEmpty()) return invalid(errors);

        List<MockOffer> offers = inStock(state, f);
        Long min = minPrice(offers, p);
        MockOffer offer = offers.stream()
                .filter(o -> min != null && min.equals(offerPrice(o, p)))
                .findFirst()
                .orElse(null);
        if (offer == null || min != cents) return fail(400, "No proxies available to order");
        if (state.balance < cents) return fail(400, "Low Balance");
        return ok(proxyView(state.buy(offer, p, cents, pickProtocol(offer, f), null)), 201);
    }

    private static void updateFreqs(MockOrder o, JsonObject body, Map<String, List<String>> errors) {
        JsonElement ipFreq = body.get("rotate_ip_freq");
        if (ipFreq != null) {
            Integer n = ipFreq.isJsonPrimitive() && ipFreq.getAsJsonPrimitive().isNumber() ? asInt(ipFreq) : null;
            if (n == null) errors.put("rotate_ip_freq", List.of("The rotate ip freq field must be an integer."));
            else if (n > 60) errors.put("rotate_ip_freq", List.of("The rotate ip freq must not be greater than 60."));
            else if (n < 0) errors.put("rotate_ip_freq", List.of("The rotate ip freq must be at least 0."));
        }
        JsonElement cityFreq = body.get("rotate_city_freq");
        if (cityFreq != null) {
            Integer n = intIn(cityFreq, CITY_FREQS);
            if (n == null) errors.put("rotate_city_freq", List.of("The selected rotate city freq is invalid."));
            else if (n != 0 && !o.cityRotation)
                errors.put("rotate_city_freq", List.of("Proxy does not support server rotation within the city."));
        }
    }

    private static void applyFreqs(MockState state, MockOrder o, JsonObject body) {
        if (body.has("rotate_ip_freq")) o.rotateIpFreq = asInt(body.get("rotate_ip_freq"));
        if (body.has("rotate_city_freq")) o.rotateCityFreq = asInt(body.get("rotate_city_freq"));
        o.updatedAt = state.now;
    }

    private static Reply updateProxy(MockState state, MockRequest req, MockOrder o) {
        JsonObject body = bodyOf(req);
        Map<String, List<String>> errors = new LinkedHashMap<>();
        updateFreqs(o, body, errors);
        if (!errors.isEmpty()) return invalid(errors);
        if (!state.active(o)) return fail(400, "Proxy expired.");
        applyFreqs(state, o, body);
        return ok(proxyView(o));
    }

    private static Reply rotateCity(MockState state, MockOrder o) {
        if (!o.cityRotation) return fail(400, "Proxy does not support server rotation within the city.");
        if (!state.active(o)) return fail(400, "Order is not on sale");
        Reply wait = cooldown(state, o.rotatedCityAt, 180);
        if (wait != null) return wait;
        o.rotatedCityAt = state.now;
        return ok(obj("message", "Proxy server within the city will be changed soon."), 202);
    }

    private static Reply fingerprintProfiles(MockOrder o) {
        if (!o.type.equals("private")) return fail(400, "Provider doesn't support fingerprint.");
        return ok(obj("profiles", FINGERPRINTS, "current", o.fingerprint));
    }

    private static Reply setFingerprint(MockState state, MockRequest req, MockOrder o) {
        JsonObject body = bodyOf(req);
        if (!body.has("fingerprint")) return invalid("fingerprint", "The fingerprint field must be present.");
        JsonElement value = body.get("fingerprint");
        if (!o.type.equals("private")) {
            return value.isJsonNull()
                    ? fail(400, "Provider doesn't support fingerprint.")
                    : invalid("fingerprint", "Provider doesn't support fingerprint.");
        }
        if (!value.isJsonNull() && (!isString(value) || !FINGERPRINTS.contains(value.getAsString()))) {
            return invalid("fingerprint", "Invalid fingerprint value.");
        }
        if (!state.active(o)) return fail(400, "Order is not on sale");
        o.fingerprint = value.isJsonNull() ? null : value.getAsString();
        o.updatedAt = state.now;
        return new Reply(204, null, null, Map.of());
    }

    private static Reply rotateByToken(MockState state, MockRequest req) {
        JsonElement fromBody = bodyOf(req).get("token");
        JsonElement token = fromBody != null && !fromBody.isJsonNull() ? fromBody : q(req, "token");
        if (absent(token)) return invalid("token", "The token field is required.");
        if (!isString(token)) return invalid("token", "The token field must be a string.");
        String t = token.getAsString();
        if (t.length() != 64) return invalid("token", "The token field must be 64 characters.");
        MockOrder o = state.orders.values().stream()
                .filter(x -> x.token.equals(t))
                .findFirst()
                .orElse(null);
        if (o == null || !state.active(o)) return fail(400, "Proxy expired or doesn't exist.");
        Reply wait = cooldown(state, o.rotatedByTokenAt, 120);
        if (wait != null) return wait;
        o.rotatedByTokenAt = state.now;
        return ok(obj("message", "Proxy IP-address will be rotated soon."), 202);
    }

    private static Reply filters(MockState state, MockRequest req) {
        List<MockOffer> offers = inStock(state, queryFilter(req, ""));
        List<String> countries = unique(map(offers, MockOffer::country));
        JsonElement geoCountry;
        if (countries.size() > 2) {
            // The backend de-duplicates with array_unique and keeps the keys: reproduce the object form.
            JsonObject o = new JsonObject();
            for (int i = 0; i < countries.size(); i++) o.addProperty(String.valueOf(i * 2), countries.get(i));
            geoCountry = o;
        } else geoCountry = array(countries);
        List<JsonObject> cities = new ArrayList<>();
        List<JsonObject> operators = new ArrayList<>();
        List<String> protocols = new ArrayList<>();
        for (MockOffer o : offers) {
            cities.add(obj("geo_city", o.city(), "geo_country", o.country()));
            operators.add(obj("geo_operator", o.operator(), "geo_country", o.country()));
            protocols.addAll(o.protocol());
        }
        return ok(obj(
                "geo_country", geoCountry,
                "geo_region", unique(map(offers, MockOffer::region)),
                "geo_city", unique(cities, JsonObject::toString),
                "geo_operator", unique(operators, JsonObject::toString),
                "type", unique(map(offers, MockOffer::type)),
                "protocol", unique(protocols)));
    }

    private static Reply tariffs(MockState state, MockRequest req) {
        List<MockOffer> offers = inStock(state, queryFilter(req, ""));
        JsonArray out = new JsonArray();
        for (int p : PERIODS) {
            Long min = minPrice(offers, p);
            if (min != null) out.add(obj("period", p, "price", fromCents(min)));
        }
        return ok(out);
    }

    private static Reply proxies(MockState state, MockRequest req) {
        String expired = req.query("expired");
        if (expired != null && !expired.equals("0") && !expired.equals("1"))
            return invalid("expired", "The selected expired is invalid.");
        JsonArray out = new JsonArray();
        for (MockOrder o : state.orders.values()) {
            if ("1".equals(expired) ? !state.active(o) : state.active(o)) out.add(proxyView(o));
        }
        return ok(out);
    }

    // ----- sale -----

    private static String catalogPrice(MockState state, String country, String type, List<Integer> periods) {
        List<MockOffer> offers = state.offers.stream()
                .filter(o -> o.country().equals(country) && o.type().equals(type) && o.stock > 0)
                .collect(Collectors.toList());
        Long min = null;
        for (int p : periods) {
            Long c = minPrice(offers, p);
            if (c != null && (min == null || c < min)) min = c;
        }
        return min == null ? null : fromCents(min);
    }

    private static Reply catalog(MockState state) {
        List<String> types = List.of("shared", "private");
        List<Integer> catalogPeriods = List.of(1, 7, 30);
        JsonArray out = new JsonArray();
        for (String country : unique(map(state.offers, MockOffer::country))) {
            JsonArray all = new JsonArray();
            for (String type : types)
                all.add(obj("type", type, "price", catalogPrice(state, country, type, catalogPeriods)));
            JsonArray periods = new JsonArray();
            for (int p : catalogPeriods) {
                JsonArray byType = new JsonArray();
                for (String type : types)
                    byType.add(obj("type", type, "price", catalogPrice(state, country, type, List.of(p))));
                periods.add(obj("period", p, "types", byType));
            }
            out.add(obj("country", country, "types", all, "periods", periods));
        }
        return ok(out);
    }

    private static Reply countries(MockState state) {
        List<String> list = unique(map(state.offers, MockOffer::country));
        list.sort(null);
        return ok(obj("data", list));
    }

    private static Reply pools(MockState state, MockRequest req) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        Integer p = period(q(req, "period"), errors, false);
        String rotation = req.query("city_rotation");
        if (rotation != null && !BOOL_ANY.contains(rotation))
            errors.put("city_rotation", List.of("The city rotation field must be true or false."));
        if (!errors.isEmpty()) return invalid(errors);
        Filter f = queryFilter(req, "");
        f.cityRotation = rotation != null && BOOL_TRUE.contains(rotation);
        List<JsonObject> items = new ArrayList<>();
        for (int per : p == null ? PERIODS : List.of(p)) {
            for (MockOffer o : inStock(state, f)) {
                Long cents = offerPrice(o, per);
                if (cents == null) continue;
                String price = fromCents(cents);
                JsonObject same = null;
                for (JsonObject i : items) {
                    JsonObject fi = i.getAsJsonObject("filters");
                    if (i.get("period").getAsInt() == per
                            && fi.get("geo_country").getAsString().equals(o.country())
                            && fi.get("type").getAsString().equals(o.type())
                            && i.get("price").getAsString().equals(price)) same = i;
                }
                if (same != null) same.addProperty("count", same.get("count").getAsInt() + o.stock);
                else
                    items.add(obj(
                            "filters",
                            obj("geo_country", o.country(), "type", o.type()),
                            "count",
                            o.stock,
                            "price",
                            price,
                            "period",
                            per));
            }
        }
        return ok(obj("data", items));
    }

    /** In-stock offers of the pool with exactly {@code cents} for {@code period}. */
    private static List<MockOffer> pool(MockState state, Filter f, int period, long cents) {
        return inStock(state, f).stream()
                .filter(o -> Long.valueOf(cents).equals(offerPrice(o, period)))
                .collect(Collectors.toList());
    }

    private static int stock(List<MockOffer> offers) {
        return offers.stream().mapToInt(o -> o.stock).sum();
    }

    private static Reply offer(MockState state, MockRequest req) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        String type = req.query("filters[type]");
        if (type == null || type.isEmpty()) errors.put("filters.type", List.of("The filters.type field is required."));
        else if (!type.equals("private") && !type.equals("shared"))
            errors.put("filters.type", List.of("The selected filters.type is invalid."));
        Integer p = period(q(req, "period"), errors, true);
        long cents = price(q(req, "price"), errors);
        JsonElement countRaw = q(req, "count");
        Integer count = countRaw == null ? null : intIn(countRaw, COUNT_1_10);
        if (countRaw == null) errors.put("count", List.of("The count field is required."));
        else if (count == null) errors.put("count", List.of("The count field must be between 1 and 10."));
        if (!errors.isEmpty()) return invalid(errors);

        String rotation = req.query("filters[city_rotation]");
        Filter f = queryFilter(req, "filters");
        f.lists.put("type", List.of(type));
        f.cityRotation = rotation != null && BOOL_TRUE.contains(rotation);
        List<MockOffer> offers = pool(state, f, p, cents);
        if (stock(offers) < count) return fail(400, "No proxies available to order");
        boolean isPrivate = type.equals("private");
        return ok(obj(
                "geo_city",
                unique(map(offers, MockOffer::city)),
                "geo_operator",
                unique(map(offers, MockOffer::operator)),
                "rotate",
                isPrivate
                        ? obj("configurable", true, "freq", null)
                        : obj("configurable", false, "freq", List.of(5, 10, 15)),
                "network",
                List.of("4g"),
                "vpn",
                false,
                "fingerprint_supported",
                isPrivate));
    }

    /** Body of {@code sale/order} and {@code deferred-orders}: filters, period, price, showcase ids. */
    private static final class SaleBody {
        Filter f;
        Integer period;
        long cents;
        final Map<String, List<String>> errors = new LinkedHashMap<>();

        SaleBody(MockRequest req) {
            JsonObject body = bodyOf(req);
            f = bodyFilter(body, errors);
            period = period(body.get("period"), errors, true);
            cents = price(body.get("price"), errors);
            boolean hasProxy = body.has("proxy_id") && !body.get("proxy_id").isJsonNull();
            boolean hasShop = body.has("referrer_shop_id")
                    && !body.get("referrer_shop_id").isJsonNull();
            if (hasProxy && !hasShop)
                errors.put(
                        "referrer_shop_id",
                        List.of("The referrer shop id field is required when proxy id is present."));
            if (hasShop && !hasProxy)
                errors.put("proxy_id", List.of("The proxy id field is required when referrer shop id is present."));
            // Showcases are not modelled: no proxy belongs to a seller.
            if (hasProxy && hasShop) errors.put("proxy_id", List.of("The proxy_id is invalid."));
        }
    }

    private static Reply saleOrder(MockState state, MockRequest req) {
        SaleBody b = new SaleBody(req);
        if (!b.errors.isEmpty()) return invalid(b.errors);
        List<MockOffer> offers = pool(state, b.f, b.period, b.cents);
        if (offers.isEmpty() || b.cents < MIN_PRICE) return fail(400, "No proxies available to order");
        if (state.balance < b.cents) return fail(400, "Insufficient funds.");
        MockOffer o = offers.get(0);
        return ok(obj("data", orderView(state.buy(o, b.period, b.cents, pickProtocol(o, b.f), null))), 201);
    }

    private static Reply batchOrder(MockState state, MockRequest req) {
        JsonObject body = bodyOf(req);
        Map<String, List<String>> errors = new LinkedHashMap<>();
        Filter f = bodyFilter(body, errors);
        Integer p = period(body.get("period"), errors, true);
        long cents = price(body.get("price"), errors);
        Integer count = intIn(body.get("count"), COUNT_2_10);
        if (body.get("count") == null) errors.put("count", List.of("The count field is required."));
        else if (count == null) errors.put("count", List.of("The count field must be between 2 and 10."));
        if (!errors.isEmpty()) return invalid(errors);

        List<MockOffer> offers = pool(state, f, p, cents);
        if (stock(offers) < count || cents < MIN_PRICE) return fail(400, "No proxies available to order");
        if (state.balance < cents * count) return fail(400, "Insufficient funds.");
        // The real job runs in the background; the mock buys all `count` at once (all or nothing).
        long id = state.nextId();
        state.batches.put(id, state.now);
        for (int i = 0; i < count; i++) {
            MockOffer o = offers.stream().filter(x -> x.stock > 0).findFirst().orElseThrow();
            state.buy(o, p, cents, pickProtocol(o, f), id);
        }
        return ok(
                obj(
                        "data",
                        obj(
                                "id",
                                id,
                                "user_id",
                                MOCK_USER_ID,
                                "filters",
                                saleFilters(f),
                                "period",
                                p,
                                "price",
                                fromCents(cents),
                                "count",
                                count,
                                "status",
                                "new",
                                "created_at",
                                iso(state.now),
                                "updated_at",
                                iso(state.now))),
                201);
    }

    private static JsonObject subscriptionView(MockState.Subscription s) {
        return obj(
                "id",
                s.id,
                "user_id",
                MOCK_USER_ID,
                "email",
                s.email,
                "filters",
                s.filters,
                "period",
                s.period,
                "check_at",
                null,
                "satisfied_at",
                null,
                "created_at",
                iso(s.at),
                "updated_at",
                iso(s.at));
    }

    private static Reply subscribe(MockState state, MockRequest req) {
        JsonObject body = bodyOf(req);
        Map<String, List<String>> errors = new LinkedHashMap<>();
        Filter f = bodyFilter(body, errors);
        Integer p = period(body.get("period"), errors, false);
        JsonElement email = body.get("email");
        if (absent(email)) errors.put("email", List.of("The email field is required."));
        else if (!isString(email) || !EMAIL.matcher(email.getAsString()).matches())
            errors.put("email", List.of("The email field must be a valid email address."));
        if (!errors.isEmpty()) return invalid(errors);

        boolean stocked =
                inStock(state, f).stream().anyMatch(o -> p == null ? !o.prices().isEmpty() : offerPrice(o, p) != null);
        if (stocked) return fail(400, "Proxy in stock");
        JsonObject filters = saleFilters(f);
        String address = email.getAsString();
        for (MockState.Subscription s : state.subscriptions) {
            if (s.email.equals(address) && Objects.equals(s.period, p) && s.filters.equals(filters))
                return ok(obj("data", subscriptionView(s)));
        }
        if (state.subscriptions.size() >= MAX_SUBSCRIPTIONS)
            return fail(429, "The limit of 25 active subscriptions has been reached");
        MockState.Subscription sub = new MockState.Subscription(state.nextId(), address, filters, p, state.now);
        state.subscriptions.add(sub);
        return ok(obj("data", subscriptionView(sub)), 201);
    }

    private static JsonObject deferredView(MockState.Deferred d) {
        return obj(
                "id",
                d.id,
                "user_id",
                MOCK_USER_ID,
                "payment_order_id",
                null,
                "shop_user_id",
                null,
                "proxy_id",
                null,
                "filters",
                d.filters,
                "period",
                d.period,
                "price",
                fromCents(d.price),
                "test_allow_real",
                false,
                // Nothing links it to a top-up in the mock, so it stays `new`.
                "status",
                "new",
                "order_id",
                null,
                "created_at",
                iso(d.at),
                "updated_at",
                iso(d.at));
    }

    private static Reply deferredOrders(MockState state, MockRequest req) {
        String status = req.query("status");
        String recent = req.query("recent");
        Map<String, List<String>> errors = new LinkedHashMap<>();
        if (status != null && !DEFERRED_STATUSES.contains(status))
            errors.put("status", List.of("The selected status is invalid."));
        if (recent != null && !recent.equals("0") && !recent.equals("1"))
            errors.put("recent", List.of("The recent field must be true or false."));
        if (!errors.isEmpty()) return invalid(errors);
        JsonArray out = new JsonArray();
        for (MockState.Deferred d : state.deferred) {
            if ((status == null || status.equals("new")) && (!"1".equals(recent) || state.now - d.at <= 30 * 60))
                out.add(deferredView(d));
        }
        return ok(obj("data", out));
    }

    private static Reply createDeferredOrder(MockState state, MockRequest req) {
        SaleBody b = new SaleBody(req);
        if (!b.errors.isEmpty()) return invalid(b.errors);
        if (pool(state, b.f, b.period, b.cents).isEmpty()) return fail(400, "No proxies available to order");
        MockState.Deferred d = new MockState.Deferred(state.nextId(), saleFilters(b.f), b.period, b.cents, state.now);
        state.deferred.add(d);
        return ok(obj("data", deferredView(d)), 201);
    }

    // ----- orders -----

    /** {@code from}/{@code to} as seconds; a value without an offset is UTC+3, as on the backend. */
    private static Long parseTime(String value) {
        String v = value.trim().replace(' ', 'T');
        if (!v.contains("T")) v = v + "T00:00:00";
        if (!ZONE.matcher(v).find()) v = v + "+03:00";
        v = v.replaceFirst("([+-]\\d{2})(\\d{2})$", "$1:$2");
        try {
            return OffsetDateTime.parse(v).toEpochSecond();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static Reply listOrders(MockState state, MockRequest req) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        Long[] bounds = new Long[2];
        String[] keys = {"from", "to"};
        for (int i = 0; i < 2; i++) {
            String v = req.query(keys[i]);
            if (v == null) continue;
            bounds[i] = parseTime(v);
            if (bounds[i] == null) errors.put(keys[i], List.of("The " + keys[i] + " field must be a valid date."));
        }
        if (!errors.isEmpty()) return invalid(errors);
        Integer asked = asInt(q(req, "page"));
        int page = asked == null || asked < 1 ? 1 : asked;
        List<MockOrder> all = state.orders.values().stream()
                .filter(o ->
                        (bounds[0] == null || o.startAt >= bounds[0]) && (bounds[1] == null || o.startAt <= bounds[1]))
                .sorted((a, b) -> Long.compare(b.id, a.id))
                .collect(Collectors.toList());
        int total = all.size();
        int lastPage = Math.max(1, (total + PER_PAGE - 1) / PER_PAGE);
        int fromIndex = Math.min(total, (page - 1) * PER_PAGE);
        List<JsonObject> data = all.subList(fromIndex, Math.min(total, page * PER_PAGE)).stream()
                .map(Handlers::buyerOrderView)
                .collect(Collectors.toList());
        String path = SITE + "v1/orders/buyer";
        Function<Integer, String> url = n -> path + "?page=" + n;
        JsonArray metaLinks = new JsonArray();
        metaLinks.add(obj(
                "url",
                page > 1 ? url.apply(page - 1) : null,
                "label",
                "&laquo; Previous",
                "page",
                page > 1 ? page - 1 : null,
                "active",
                false));
        for (int i = 1; i <= lastPage; i++)
            metaLinks.add(obj("url", url.apply(i), "label", String.valueOf(i), "page", i, "active", i == page));
        metaLinks.add(obj(
                "url",
                page < lastPage ? url.apply(page + 1) : null,
                "label",
                "Next &raquo;",
                "page",
                page < lastPage ? page + 1 : null,
                "active",
                false));
        return ok(obj(
                "data", data,
                "links",
                        obj(
                                "first",
                                url.apply(1),
                                "last",
                                url.apply(lastPage),
                                "prev",
                                page > 1 ? url.apply(page - 1) : null,
                                "next",
                                page < lastPage ? url.apply(page + 1) : null),
                "meta",
                        obj(
                                "current_page", page,
                                "from", data.isEmpty() ? null : (page - 1) * PER_PAGE + 1,
                                "last_page", lastPage,
                                "links", metaLinks,
                                "path", path,
                                "per_page", PER_PAGE,
                                "to", data.isEmpty() ? null : (page - 1) * PER_PAGE + data.size(),
                                "total", total)));
    }

    private static Reply updateOrder(MockState state, MockRequest req, MockOrder o) {
        JsonObject body = bodyOf(req);
        Map<String, List<String>> errors = new LinkedHashMap<>();
        updateFreqs(o, body, errors);
        JsonElement prolong = body.get("prolong_period");
        if (prolong != null && !prolong.isJsonNull() && intIn(prolong, o.periods) == null)
            errors.put("prolong_period", List.of("The selected renewal period is not available."));
        if (!errors.isEmpty()) return invalid(errors);
        if (!state.active(o)) return fail(400, "Proxy expired.");
        applyFreqs(state, o, body);
        if (prolong != null) o.prolongPeriod = prolong.isJsonNull() ? null : asInt(prolong);
        return ok(obj("data", orderView(o)));
    }

    private static Reply rotateOrder(MockState state, MockOrder o) {
        if (!state.active(o)) return fail(400, "Order is not on sale");
        Reply wait = cooldown(state, o.rotatedByOrderAt, 60);
        if (wait != null) return wait;
        o.rotatedByOrderAt = state.now;
        return ok(obj("rotate_ip_available_in", 60), 202);
    }

    private static Reply changeProtocol(MockState state, MockRequest req, MockOrder o) {
        JsonElement to = bodyOf(req).get("protocol");
        if (to == null || to.isJsonNull()) return invalid("protocol", "The protocol field is required.");
        String p = isString(to) ? to.getAsString() : "";
        if ((!p.equals("http") && !p.equals("socks5")) || p.equals(o.protocol))
            return invalid("protocol", "The selected protocol is invalid.");
        if (!state.active(o) || !o.protocols.contains(p) || o.protocolChanges >= 2)
            return fail(400, "Protocol change is not available.");
        JsonObject changes =
                obj("protocol", obj("from", o.protocol, "to", p), "port", obj("from", o.port, "to", o.port + 10_000));
        o.protocol = p;
        o.port += 10_000;
        o.protocolChanges++;
        o.updatedAt = state.now;
        long id = state.nextId();
        return ok(
                obj(
                        "data",
                        obj(
                                "id",
                                id,
                                "order_id",
                                o.id,
                                "changes",
                                changes,
                                "created_at",
                                iso(state.now),
                                "updated_at",
                                iso(state.now))),
                201);
    }

    private static JsonObject recoveryView(MockState.Recovery r) {
        return obj(
                "id",
                r.id,
                "order_id",
                r.orderId,
                "replace_allowed",
                r.replaceAllowed,
                "state",
                "postcheck",
                "precheck",
                false,
                "reboot",
                "success",
                "postcheck",
                true,
                "replace",
                null,
                "replace_changes",
                null,
                // The mock recovers at once: the reboot helps.
                "status",
                "success",
                "ticket_id",
                null,
                "available_in",
                0,
                "created_at",
                iso(r.at),
                "updated_at",
                iso(r.at));
    }

    private static Reply recover(MockState state, MockRequest req, MockOrder o) {
        JsonElement allowed = bodyOf(req).get("replace_allowed");
        if (allowed == null || allowed.isJsonNull())
            return invalid("replace_allowed", "The replace allowed field is required.");
        if (!isBoolean(allowed)) return invalid("replace_allowed", "The replace allowed field must be true or false.");
        if (!o.type.equals("private")) return fail(400, "Recovery is not supported.");
        if (!state.active(o)) return fail(400, "Order is not on sale");
        MockState.Recovery r = new MockState.Recovery(state.nextId(), o.id, allowed.getAsBoolean(), state.now);
        state.recoveries.put(r.id, r);
        return ok(obj("data", recoveryView(r)), 201);
    }

    private static Reply feedback(MockState state, MockRequest req, MockOrder o) {
        JsonObject body = bodyOf(req);
        Map<String, List<String>> errors = new LinkedHashMap<>();
        Boolean rating = null;
        JsonElement r = body.get("rating");
        if (r != null) {
            String s = r.isJsonPrimitive() ? r.getAsString() : "";
            if (s.equals("true") || s.equals("1")) rating = true;
            else if (s.equals("false") || s.equals("0")) rating = false;
            else errors.put("rating", List.of("The rating field must be true or false."));
        }
        JsonElement review = body.get("review");
        if (review != null
                && (!isString(review)
                        || review.getAsString().length() < 4
                        || review.getAsString().length() > 255))
            errors.put("review", List.of("The review field must be between 4 and 255 characters."));
        if (!errors.isEmpty()) return invalid(errors);
        MockState.Feedback existing = state.feedback.get(o.id);
        MockState.Feedback fb = existing != null ? existing : new MockState.Feedback(state.nextId(), o.id, state.now);
        if (rating != null) fb.rating = rating;
        if (review != null) fb.review = review.getAsString();
        fb.updatedAt = state.now;
        state.feedback.put(o.id, fb);
        JsonObject data = obj(
                "id", fb.id,
                "order_id", o.id,
                "rating", fb.rating,
                "review", fb.review,
                "created_at", iso(fb.createdAt),
                "updated_at", iso(fb.updatedAt));
        return ok(obj("data", data), existing != null ? 200 : 201);
    }

    private static Reply vpnConfig(MockState state, MockOrder o) {
        if (!state.active(o)) return fail(400, "Order is not on sale");
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "text/plain; charset=UTF-8");
        headers.put("Content-Disposition", "attachment; filename=\"config.ovpn\"");
        return new Reply(
                200, null, "client\ndev tun\nproto udp\nremote " + o.host + " 1194\nauth-user-pass\n", headers);
    }

    // ----- account -----

    private static Reply payment(MockState state) {
        long spent = state.orders.values().stream().mapToLong(o -> o.price).sum();
        return ok(obj(
                "data",
                obj(
                        "payment",
                        obj(
                                "id",
                                MOCK_USER_ID,
                                "id_user",
                                MOCK_USER_ID,
                                "spent",
                                spent / 100.0,
                                "income_usd",
                                0,
                                "income_now",
                                0,
                                "created_at",
                                iso(state.now),
                                "updated_at",
                                iso(state.now),
                                "balance",
                                state.balance / 100.0),
                        "bonus",
                        null)));
    }

    private static Reply checkBalance(MockState state, MockRequest req) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        long cents = price(q(req, "price"), errors);
        JsonElement countRaw = q(req, "count");
        Integer count = countRaw == null ? null : intIn(countRaw, COUNT_1_10);
        if (countRaw == null) errors.put("count", List.of("The count field is required."));
        else if (count == null) errors.put("count", List.of("The count field must be between 1 and 10."));
        if (!errors.isEmpty()) return invalid(errors);
        long total = cents * count;
        boolean enough = state.balance >= total;
        long usage = enough ? total : Math.max(state.balance, 0);
        return ok(obj(
                "data",
                obj(
                        "enough",
                        enough,
                        "lack",
                        fromCents(enough ? 0 : total - Math.max(state.balance, 0)),
                        "bonus_usage",
                        "0.00",
                        "bonus_left",
                        "0.00",
                        "bonus_credit",
                        "0.00",
                        "balance_usage",
                        fromCents(usage),
                        "balance_left",
                        fromCents(state.balance - usage))));
    }

    // ----- routing -----

    @FunctionalInterface
    private interface OrderHandler {
        Reply handle(MockState state, MockRequest req, MockOrder order);
    }

    /** Wraps a handler of one order: 404 for an unknown id. */
    private static Handler withOrder(OrderHandler fn) {
        return (state, req, params) -> {
            MockOrder o = state.orders.get(params[0]);
            return o != null ? fn.handle(state, req, o) : notFound("Order");
        };
    }

    private static Route route(String method, String pattern, Handler handler) {
        return new Route(Set.of(method), pattern, handler, false);
    }

    static final List<Route> ROUTES = List.of(
            // Client API
            route("GET", "^client/v1/balance$", (s, r, p) -> ok(obj("balance", fromCents(s.balance)))),
            route("GET", "^client/v1/filters$", (s, r, p) -> filters(s, r)),
            route("GET", "^client/v1/tariffs$", (s, r, p) -> tariffs(s, r)),
            route("POST", "^client/v1/order$", (s, r, p) -> order(s, r)),
            route("GET", "^client/v1/proxies$", (s, r, p) -> proxies(s, r)),
            route("GET", "^client/v1/proxies/(\\d+)$", withOrder((s, r, o) -> ok(proxyView(o)))),
            route("PUT", "^client/v1/proxies/(\\d+)$", withOrder(Handlers::updateProxy)),
            route("POST", "^client/v1/proxies/(\\d+)/rotate-city$", withOrder((s, r, o) -> rotateCity(s, o))),
            route(
                    "GET",
                    "^client/v1/proxies/(\\d+)/fingerprint-profiles$",
                    withOrder((s, r, o) -> fingerprintProfiles(o))),
            route("PUT", "^client/v1/proxies/(\\d+)/fingerprint$", withOrder(Handlers::setFingerprint)),
            new Route(Set.of("GET", "POST", "PUT"), "^client/v1/rotate$", (s, r, p) -> rotateByToken(s, r), true),

            // api/v1: sale
            new Route(Set.of("GET"), "^v1/sale/catalog$", (s, r, p) -> catalog(s), true),
            new Route(Set.of("GET"), "^v1/sale/countries$", (s, r, p) -> countries(s), true),
            route("GET", "^v1/sale/pools$", (s, r, p) -> pools(s, r)),
            route("GET", "^v1/sale/offer$", (s, r, p) -> offer(s, r)),
            route("POST", "^v1/sale/order$", (s, r, p) -> saleOrder(s, r)),
            route("POST", "^v1/sale/batchOrder$", (s, r, p) -> batchOrder(s, r)),
            route("POST", "^v1/sale/order/subscriptions$", (s, r, p) -> subscribe(s, r)),
            route("GET", "^v1/deferred-orders$", (s, r, p) -> deferredOrders(s, r)),
            route("POST", "^v1/deferred-orders$", (s, r, p) -> createDeferredOrder(s, r)),

            // api/v1: orders
            route("GET", "^v1/orders/buyer$", (s, r, p) -> listOrders(s, r)),
            route("PUT", "^v1/orders/(\\d+)$", withOrder(Handlers::updateOrder)),
            route("POST", "^v1/orders/(\\d+)/rotate$", withOrder((s, r, o) -> rotateOrder(s, o))),
            route(
                    "GET",
                    "^v1/orders/(\\d+)/credentials$",
                    withOrder((s, r, o) -> s.active(o)
                            ? ok(obj(
                                    "data",
                                    obj(
                                            "protocol", o.protocol,
                                            "host", o.host,
                                            "port", o.port,
                                            "login", o.login,
                                            "password", o.password)))
                            : fail(400, "Order is not on sale"))),
            route(
                    "GET",
                    "^v1/orders/(\\d+)/external-ip$",
                    withOrder((s, r, o) ->
                            s.active(o) ? ok(obj("ip", "192.0.2." + o.id % 256)) : fail(400, "Order is not on sale"))),
            route("GET", "^v1/orders/(\\d+)/vpn-config$", withOrder((s, r, o) -> vpnConfig(s, o))),
            route("POST", "^v1/orders/(\\d+)/protocol-change$", withOrder(Handlers::changeProtocol)),
            route("POST", "^v1/orders/(\\d+)/recover$", withOrder(Handlers::recover)),
            route("GET", "^v1/proxy-recoveries/(\\d+)$", (s, r, p) -> {
                MockState.Recovery rec = s.recoveries.get(p[0]);
                return rec != null ? ok(obj("data", recoveryView(rec))) : notFound("ProxyRecovery");
            }),
            route("POST", "^v1/orders/(\\d+)/feedback$", withOrder(Handlers::feedback)),

            // api/v1: account
            route("GET", "^v1/user/payment$", (s, r, p) -> payment(s)),
            route("GET", "^v1/user/payment/check-balance$", (s, r, p) -> checkBalance(s, r)),
            route("GET", "^v1/config/periods$", (s, r, p) -> ok(obj("data", PERIODS))),
            route(
                    "GET",
                    "^v1/config/fee$",
                    (s, r, p) -> ok(obj("data", obj("percent", FEE_PERCENT, "min", fromCents(MIN_PRICE))))));
}
