# Changelog

## 1.0.0

First release: a Java client for the OnlineProxy API, ported from the structure of `onlinesim-java-api` 2.x
with the public surface of `onlineproxy-js-api` 2.0.0. See the [docs](https://on-org.github.io/onlineproxy-java-api/).

### Added

- Coordinates `io.github.s00d:onlineproxy-api`, package `ru.onlinesim.onlineproxy`. Java 11+, `java.net.http` behind a
  `Transport` interface, Gson as the only dependency.
- One client: `new OnlineProxy(apiKey)` or `OnlineProxy.builder()` (`apiKey`, `baseUrl`, `lang`, `timeout`,
  `transport`), immutable and thread-safe, with four sections:
  - `client()` (Client API): `balance`, `filters`, `tariffs`, `order`, `proxies`, `proxy`, `updateProxy`,
    `rotateCity`, `fingerprintProfiles`, `setFingerprint`, `rotate` (by rotation token, no bearer token).
  - `sale()`: `catalog`, `countries`, `pools`, `offer`, `orderMany`, `batchOrder`, `subscribe`, `deferredOrders`,
    `createDeferredOrder`.
  - `orders()`: `list` (`Page<BuyerOrder>`), `update` (`OrderUpdate`), `rotate`, `credentials`, `externalIp`,
    `vpnConfig`, `changeProtocol`, `recover`, `recovery`, `feedback`.
  - `account()`: `payment`, `checkBalance`, `periods`, `fee`.
- `ProxyFilter`, an immutable builder of the purchase filters.
- Immutable models with record-style accessors that mirror the OpenAPI specs; money stays a decimal `String`
  (`BigDecimal` where the server sends a number); `/filters` lists that arrive as objects are normalized to lists.
- Unchecked exceptions by HTTP status: `ApiException` (`getStatus`, `getErrors`, `getBody`) with `AuthException`
  (401/403), `BannedException` (456), `NotFoundException` (404), `ValidationException` (422), `RateLimitException`
  (429, `getRetryAfter`); `TransportException` for network errors, timeouts and non-JSON bodies. An HTTP 200
  `{"error": …}` billing answer is an `ApiException` with status 200.
- `MockOnlineProxy` (package `ru.onlinesim.onlineproxy.mock`): an in-process fake of the API for offline tests, with
  a balance, offers, orders, rotation cooldowns and a clock that moves only with `advanceClock`. See the
  [testing guide](https://on-org.github.io/onlineproxy-java-api/testing).
