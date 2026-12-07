---
title: Changelog
description: Release notes of onlineproxy-java-api.
navigation:
  order: 6
---

The full history is in [CHANGELOG.md](https://github.com/on-org/onlineproxy-java-api/blob/main/CHANGELOG.md).

## 1.0.0

First release: a Java port of the OnlineProxy SDK, with the structure of `onlinesim-java-api`.

- Coordinates `io.github.s00d:onlineproxy-api:1.0.0`, package `ru.onlinesim.onlineproxy`. Java 11+, Gson as the only dependency.
- One client, `new OnlineProxy(apiKey)` or `OnlineProxy.builder()`, with four sections: `client.client()` (Client API), `client.sale()`, `client.orders()`, `client.account()` — the whole buyer API.
- Money stays a decimal string; models follow the OpenAPI specs, with record-style accessors.
- Unchecked exceptions by HTTP status: `ApiException`, `AuthException`, `BannedException`, `NotFoundException`, `ValidationException`, `RateLimitException` (`getRetryAfter()`), `TransportException`.
- `MockOnlineProxy` (`ru.onlinesim.onlineproxy.mock`), an offline fake of the API for your tests — see [Testing](/testing).
