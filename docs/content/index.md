---
title: onlineproxy-java-api
description: Java 11+ client for the OnlineProxy API — buy mobile proxies, manage and rotate them.
---

## Install

Java 11 or newer. HTTP goes through the JDK's `java.net.http.HttpClient`; the only dependency is Gson.

::code-group
```groovy [Gradle]
implementation 'io.github.s00d:onlineproxy-api:1.0.0'
```

```kotlin [Gradle (Kotlin)]
implementation("io.github.s00d:onlineproxy-api:1.0.0")
```

```xml [Maven]
<dependency>
  <groupId>io.github.s00d</groupId>
  <artifactId>onlineproxy-api</artifactId>
  <version>1.0.0</version>
</dependency>
```
::

## Quick start

Check the balance, pick a tariff, buy a proxy, rotate its IP.

```java
import java.util.List;
import ru.onlinesim.onlineproxy.OnlineProxy;
import ru.onlinesim.onlineproxy.Proxy;
import ru.onlinesim.onlineproxy.ProxyFilter;
import ru.onlinesim.onlineproxy.Tariff;

public class QuickStart {
  public static void main(String[] args) {
    OnlineProxy client = new OnlineProxy(System.getenv("ONLINEPROXY_KEY"));

    System.out.println("balance: " + client.client().balance().balance() + " USD");

    ProxyFilter filters = ProxyFilter.create().geoCountry("DE").type("private");
    List<Tariff> tariffs = client.client().tariffs(filters);
    if (tariffs.isEmpty()) throw new IllegalStateException("nothing on sale");
    Tariff tariff = tariffs.get(0);

    // The price must be the current tariff price; the balance is charged.
    Proxy proxy = client.client().order(filters, tariff.period(), tariff.price());
    System.out.println(proxy.protocol() + "://" + proxy.login() + ":" + proxy.password() + "@" + proxy.host() + ":" + proxy.port());

    if (proxy.rotateIpUrl() != null) client.client().rotate(proxy.rotateIpUrl());
  }
}
```

## Client options

```java
import java.time.Duration;
import ru.onlinesim.onlineproxy.OnlineProxy;

OnlineProxy client = OnlineProxy.builder()
    .apiKey("your-token")
    .lang("en")
    .timeout(Duration.ofSeconds(15))
    .build();
```

| Option | Type | Default | Description |
|---|---|---|---|
| `apiKey` | `String` | — | API token (`<id>\|<secret>`), sent as `Authorization: Bearer <apiKey>`, never in the URL. Not needed for `client().rotate`, `sale().catalog`, `sale().countries`. |
| `baseUrl` | `String` | `https://onlineproxy.io/api/` | API root; the client appends `client/v1/…` or `v1/…`. Trailing slash optional. |
| `lang` | `String` | — | Language of server messages (`lang` query parameter), e.g. `en`, `ru`. Unset: the account language. |
| `timeout` | `Duration` | 30 s | Per-request timeout. |
| `transport` | `Transport` | `HttpTransport` | HTTP transport: your own `HttpClient` (proxy, TLS), or a fake in tests. |

`new OnlineProxy(apiKey)` uses the defaults. The client is immutable and thread-safe; share one instance. Every request sends `Accept: application/json` and `User-Agent: onlineproxy-java-api/<version>`.

Sections: [`client.client()`](/client) (Client API: buy one proxy, manage, rotate), [`client.sale()`](/sale) (catalog, pools, batch and deferred purchases), [`client.orders()`](/orders) (bought orders), [`client.account()`](/account) (balances, config). Offline testing: [MockOnlineProxy](/testing).

Response objects are immutable, with record-style accessors named after the server's fields (`rotate_ip_url` → `rotateIpUrl()`, `private` → `isPrivate()`); `toString()` gives the JSON with the server's names. Money is a decimal `String` (`"2.50"`) — never a `double` — except `account().payment()` amounts and `account().fee().percent()`, which the server sends as numbers and come back as `BigDecimal`; dates are ISO-8601 strings. The `{"data": …}` wrapper of the `v1` API is removed, except for the paginated `orders().list()`. The lists of `client().filters()` are always lists (the server may send objects with numeric keys). Fields the server may omit or send as `null` are `null` (boxed types).

Inputs: filters are a `ProxyFilter` — `geoCountry`, `geoRegion`, `geoCity`, `geoOperator`, `type`, `protocol` (lists; empty = any), plus `cityRotation` for purchases. `null` for a filter means no filter.

A proxy or a custom TLS setup goes through your own `HttpClient`:

```java
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import ru.onlinesim.onlineproxy.HttpTransport;
import ru.onlinesim.onlineproxy.OnlineProxy;

HttpClient http = HttpClient.newBuilder()
    .proxy(ProxySelector.of(new InetSocketAddress("proxy.local", 3128)))
    .build();
OnlineProxy client = OnlineProxy.builder().apiKey("your-token").transport(new HttpTransport(http)).build();
```

## Error handling

Every exception is unchecked and extends `OnlineProxyException`. Branch on the class or `getStatus()`, never on `getMessage()`: it is localized.

| Class | When | Fields |
|---|---|---|
| `ApiException` | Any error answer: 400 business refusals, 500, and HTTP 200 `{"error": "…"}` (billing errors of `sale().orderMany`, `sale().batchOrder`, `account().checkBalance`). | `getStatus()`, `getMessage()`, `getErrors()`, `getBody()` |
| `AuthException` | 401 (missing or wrong token, API access disabled, IP not allowed) or 403 (another account's resource). Subclass of `ApiException`. | as `ApiException` |
| `BannedException` | 456: the account is banned. Subclass of `ApiException`. | as `ApiException` |
| `NotFoundException` | 404: unknown id. Subclass of `ApiException`. | as `ApiException` |
| `ValidationException` | 422; `getErrors()` maps a field path (`filters.type`) to messages. Subclass of `ApiException`. | as `ApiException` |
| `RateLimitException` | 429: rate limit (60/min Client API, 120/min `v1`) or a per-proxy cooldown. Subclass of `ApiException`. | `getRetryAfter()` (seconds, `null` without `Retry-After`) |
| `TransportException` | Network error, request timeout, or a body that is not JSON. | `getStatus()` (`null` without a response), `getBody()` (first 500 chars) |

```java
import ru.onlinesim.onlineproxy.RateLimitException;
import ru.onlinesim.onlineproxy.ValidationException;

try {
  client.orders().rotate(3122);
} catch (RateLimitException e) {
  Integer seconds = e.getRetryAfter();
  System.out.println("retry in " + (seconds != null ? seconds : 60) + " s");
} catch (ValidationException e) {
  System.out.println(e.getErrors());
}
```

A path id below 1 throws `IllegalArgumentException` before any request is sent.
