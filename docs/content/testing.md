---
title: Testing
description: Test your integration offline with MockOnlineProxy — no network, token or money.
navigation:
  order: 5
---

`MockOnlineProxy` (package `ru.onlinesim.onlineproxy.mock`) is an in-process fake of the OnlineProxy API that ships in the main jar. It is a `Transport` that answers like the real backend — same shapes, same statuses and messages, `Retry-After` on cooldowns — and keeps a balance, offers, orders and their rotation times. Your code talks to a normal `OnlineProxy` client, so nothing in it changes for tests. It is deterministic: ids, logins, ports and rotation tokens come from a counter, and time stands still until you call `advanceClock`. Thread-safe: requests and test helpers are serialised.

## Setup

```java
import ru.onlinesim.onlineproxy.OnlineProxy;
import ru.onlinesim.onlineproxy.mock.MockOnlineProxy;
import ru.onlinesim.onlineproxy.mock.MockOptions;

MockOnlineProxy mock = new MockOnlineProxy(MockOptions.defaults().balance("10.00"));
OnlineProxy client = mock.client(); // an OnlineProxy wired to the mock
```

```java
new MockOnlineProxy()
new MockOnlineProxy(MockOptions options)

MockOptions.defaults()
    .apiKey(String apiKey)           // default "mock-key"
    .balance(String usd)             // default "100.00"
    .offers(List<MockOffer> offers)  // replaces the defaults
    .clock(Instant start)            // default 2026-01-01T00:00:00Z
```

| Option | Default | Description |
|---|---|---|
| `apiKey` | `"mock-key"` | Token the mock accepts. `mock.client()` uses it; `mock.client(b -> b.apiKey("x"))` tests a wrong one (401). |
| `balance` | `"100.00"` | Starting balance, USD, a decimal string. |
| `offers` | DE private and US shared, see below | What is on sale. |
| `clock` | `2026-01-01T00:00:00Z` | Start of the mock clock; it moves only with `advanceClock`. |

`MockOffer`: `new MockOffer(country, type, operator, city, protocol, prices, stock)` with `prices` a `Map<Integer, String>` (period → `"2.50"`); `.region(name)` and `.cityRotation(flag)` return a copy with that set (city rotation defaults to private offers only). Defaults:

| country | type | operator / city | prices (1 / 7 / 30 days) | stock | city rotation |
|---|---|---|---|---|---|
| `DE` | `private` | Vodafone / Berlin | `2.50` / `12.00` / `40.00` | 5 | yes |
| `US` | `shared` | Verizon / New York | `0.90` / `5.00` / `18.00` | 5 | no |

`mock.client(Consumer<OnlineProxy.Builder>)` takes the usual [client options](/#client-options); the transport is always the mock's. To build the client yourself, pass `mock.transport()`; any `baseUrl` works:

```java
import ru.onlinesim.onlineproxy.OnlineProxy;
import ru.onlinesim.onlineproxy.mock.MockOnlineProxy;

MockOnlineProxy mock = new MockOnlineProxy();
OnlineProxy client = OnlineProxy.builder().apiKey("mock-key").transport(mock.transport()).build();
```

## A full example

Buy a proxy, rotate its IP, hit the 120-second cooldown, move the clock, rotate again. No sleeping: the cooldown follows the mock clock.

```java
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import ru.onlinesim.onlineproxy.OnlineProxy;
import ru.onlinesim.onlineproxy.Proxy;
import ru.onlinesim.onlineproxy.ProxyFilter;
import ru.onlinesim.onlineproxy.RateLimitException;
import ru.onlinesim.onlineproxy.Tariff;
import ru.onlinesim.onlineproxy.mock.MockOnlineProxy;
import ru.onlinesim.onlineproxy.mock.MockOptions;

class RotateTest {
    @Test
    void rotatesWaitsOutTheCooldownRotatesAgain() {
        MockOnlineProxy mock = new MockOnlineProxy(MockOptions.defaults().balance("10.00"));
        OnlineProxy client = mock.client();

        ProxyFilter de = ProxyFilter.create().geoCountry("DE");
        Tariff tariff = client.client().tariffs(de).get(0);
        Proxy proxy = client.client().order(de, tariff.period(), tariff.price());
        assertEquals("7.50", mock.balance());

        client.client().rotate(proxy.rotateIpUrl());
        RateLimitException e = assertThrows(RateLimitException.class, () -> client.client().rotate(proxy.rotateIpUrl()));
        assertEquals(120, e.getRetryAfter());

        mock.advanceClock(120);
        client.client().rotate(proxy.rotateIpUrl()); // queued again
    }
}
```

## Errors

`failNext(status[, body[, path]])` makes the next request (or the next one to `path`, relative to `/api/`) answer that status; `body` is a JSON string. Without a body it sends the server's default: `{"message": "Unauthenticated."}` for 401, `Too Many Attempts.` plus `Retry-After: 60` for 429, `Banned` for 456, `{message, errors: {}}` for 422. `failNext(200, "{\"error\":\"WARNING_LOW_BALANCE\"}")` reproduces the billing answer the server sends with HTTP 200. `failNextTransport([status, path])` makes the next request fail with a non-JSON body (`TransportException`, default HTTP 502).

```java
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import ru.onlinesim.onlineproxy.ApiException;
import ru.onlinesim.onlineproxy.BannedException;
import ru.onlinesim.onlineproxy.OnlineProxy;
import ru.onlinesim.onlineproxy.TransportException;
import ru.onlinesim.onlineproxy.mock.MockOnlineProxy;

class FailuresTest {
    @Test
    void mapsServerFailuresToTypedExceptions() {
        MockOnlineProxy mock = new MockOnlineProxy();
        OnlineProxy client = mock.client();

        mock.failNext(456);
        assertThrows(BannedException.class, () -> client.client().balance());

        mock.failNext(200, "{\"error\":\"WARNING_LOW_BALANCE\"}", "v1/sale/order");
        ApiException e = assertThrows(ApiException.class, () -> client.sale().orderMany(null, 1, "2.50"));
        assertEquals(200, e.getStatus());
        assertEquals("WARNING_LOW_BALANCE", e.getMessage());

        mock.failNextTransport(503, null);
        assertThrows(TransportException.class, () -> client.client().balance());

        assertEquals("100.00", client.client().balance().balance()); // one-shot
    }
}
```

The state produces the real errors too: 401 `Unauthenticated.` without a valid token, 404 `Order not found.` for an unknown id, 422 with `getErrors()` for invalid parameters, 400 `No proxies available to order` for a wrong price or no stock, `Low Balance` / `Insufficient funds.` when the balance is short, `Order is not on sale` / `Proxy expired.` for an expired order, 429 with `Retry-After` on the rotation cooldowns (token 120 s, order 60 s, city 180 s).

## Inspecting requests

`mock.requests()` lists every request received as `MockRequest`: `method()`, `path()` (relative to `/api/`), `query()` (decoded, in the order sent; a repeated key such as `geo_country[]` has every value), `query(key)` (first value), `body()` (the JSON as sent, `null` without one) and `headers()` (lowercase names).

```java
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import ru.onlinesim.onlineproxy.ProxyFilter;
import ru.onlinesim.onlineproxy.mock.MockOnlineProxy;
import ru.onlinesim.onlineproxy.mock.MockRequest;

class FiltersTest {
    @Test
    void sendsFiltersWithBrackets() {
        MockOnlineProxy mock = new MockOnlineProxy();
        mock.client().client().tariffs(ProxyFilter.create().geoCountry("DE", "US"));

        MockRequest req = mock.requests().get(0);
        assertEquals("GET", req.method());
        assertEquals("client/v1/tariffs", req.path());
        assertEquals(List.of("DE", "US"), req.query().get("geo_country[]"));
        assertEquals("Bearer mock-key", req.headers().get("authorization"));
    }
}
```

## Control API

| Member | Description |
|---|---|
| `client()` / `client(Consumer<OnlineProxy.Builder>)` | A normal `OnlineProxy` wired to the mock. |
| `transport()` | The fake `Transport`. |
| `setBalance(amount)` / `balance()` | Set / read the balance, a decimal string. |
| `addOffer(offer)` | Put an offer on sale. |
| `setStock(country, type, n)` | Set the stock of an offer; throws for an unknown one. |
| `advanceClock(seconds)` | Move time forward: cooldowns run down, orders expire. |
| `expire(orderId)` | The order ends now. |
| `failNext(status[, body[, path]])` | The next request answers that status and body. |
| `failNextTransport([status, path])` | The next request fails with a non-JSON body. |
| `orders()` | Snapshots of the bought orders (`MockOrder`), for assertions. |
| `requests()` | Log of the requests received. |
| `reset()` | Back to the constructor's state (balance, offers, clock). |

## What the mock does

- **Client API**: `filters` lists the values of offers in stock (`geo_country` arrives as an object with numeric keys when there are more than two countries, as on the server — the client normalizes it); `tariffs` gives the minimum price per period; `order` takes the exact minimum price, charges the balance and lowers the stock; `proxies` splits active and expired by the clock; `updateProxy` validates the frequencies; fingerprints work on private proxies only.
- **Sale**: `catalog`, `countries`, `pools` and `offer` are derived from the offers; `orderMany` buys at an exact pool price; `batchOrder` buys all `count` at once or answers 400; showcase purchases (`proxyId`) are not modelled (422 `The proxy_id is invalid.`); subscriptions and deferred orders are stored (deferred ones stay `new`: nothing links them to a top-up).
- **Orders**: paginated 15 per page with `links`/`meta`; `externalIp` is `192.0.2.<id mod 256>`; `vpnConfig` is a `text/plain` `config.ovpn`; `changeProtocol` switches protocol and port (at most twice); `recover` succeeds at once; `feedback` answers 201, then 200.
- **Account**: `payment` amounts are numbers, bonus `null`; `checkBalance` uses the money balance only; `periods` `[1, 7, 14, 30]`; `fee` 30 % / `0.30`.
- Not imitated: the global rate limits (60/120 per minute), bonuses, reboot intervals of recoveries, another account's resources (403).
