---
title: Orders
description: Bought orders — list, settings, rotation, credentials, VPN config, protocol change, recovery, feedback — client.orders().
navigation:
  order: 3
---

An order is a bought proxy; its `id()` is the proxy `id()` of the [Client API](/client).

`Order`: `id()`, `proxyId()`, `userId()`, `login()`, `password()`, `protocol()`, `host()`, `port()`, `ipVersion()`, `isPrivate()`, `geoCountry()`, `geoRegion()`, `geoCity()`, `geoOperator()`, `rotateIpToken()`, `rotateIpFreq()`, `ipRotatedAt()`, `cityRotation()`, `rotateCityFreq()`, `cityRotatedAt()`, `credentialsChangedAt()`, `credentialsChangeSeenAt()`, `fingerprint()`, `price()`, `fee()`, `income()`, `bonus()`, `prolongPeriod()`, `prolongStatus()`, `prolongOrderId()`, `period()`, `batchOrderId()`, `stopAt()`, `createdAt()`, `updatedAt()`. Money fields are decimal strings.

All methods can throw `AuthException` (401, or 403 for another account's order), `NotFoundException`, `BannedException`, `RateLimitException` and `TransportException`.

## list

Your orders, newest first, 15 per page.

```java
Page<BuyerOrder> list()
Page<BuyerOrder> list(String from, String to, Integer page)
```

| Param | Type | Description |
|---|---|---|
| `from`, `to` | `String` | Creation time bounds, inclusive, or `null`. Prefer ISO-8601 with an offset: a value without one is read as UTC+3. |
| `page` | `Integer` | From 1, or `null`. |

`Page<T>`: `data()`, `links()` (`first()`, `last()`, `prev()`, `next()`), `meta()` (`currentPage()`, `from()`, `lastPage()`, `links()`, `path()`, `perPage()`, `to()`, `total()`). `BuyerOrder` is an `Order` plus `proxy()`, `cashback()`, `debitBonusTransaction()`, `creditBonusTransaction()`.

```java
Page<BuyerOrder> page = client.orders().list(null, null, 1);
System.out.println(page.meta().total() + " orders");
```

## update

Changes rotation intervals and auto-renewal; fields not set keep their values.

```java
Order update(long id, OrderUpdate update)
```

`OrderUpdate.create()` is an immutable builder:

| Setter | Type | Description |
|---|---|---|
| `rotateIpFreq` | `int` | Minutes, 0–60; `0` — off. |
| `rotateCityFreq` | `int` | Hours: 0, 2, 8, 12 or 24; `0` — off. |
| `prolongPeriod` | `Integer` | Auto-renewal period, days; `null` turns it off. |

```java
Order order = client.orders().update(id, OrderUpdate.create().prolongPeriod(30));
```

Errors: `ValidationException` (`The selected renewal period is not available.`, `Renewal is not available.`), `ApiException` 400 `Proxy expired.`.

## rotate

Queues an IP rotation. Once per 60 s per order.

```java
OrderRotation rotate(long id)
```

```java
int nextInSeconds = client.orders().rotate(id).rotateIpAvailableIn();
```

Errors: `RateLimitException` (cooldown), `ApiException` 400 (no IP rotation, or not active).

## credentials

Current connection settings of an active order. 10 requests per minute per user.

```java
Credentials credentials(long id)
```

`Credentials`: `protocol()` (`http`, `socks5`), `host()`, `port()`, `login()`, `password()`.

```java
Credentials c = client.orders().credentials(id);
```

Errors: `ApiException` 400 `Order is not on sale`.

## externalIp

The IP address seen through the proxy. Can take about 10 s.

```java
ExternalIp externalIp(long id)
```

```java
String ip = client.orders().externalIp(id).ip();
```

Errors: `ApiException` 400 (not active, IP not determined).

## vpnConfig

Downloads the OpenVPN configuration of an active order whose provider supports it.

```java
VpnConfig vpnConfig(long id)
```

`VpnConfig`: `contentType()` — `text/plain` (a `config.ovpn`) or `application/zip`, depending on the provider; `filename()` (may be `null`); `bytes()`.

```java
import java.nio.file.Files;
import java.nio.file.Paths;

VpnConfig file = client.orders().vpnConfig(id);
Files.write(Paths.get(file.filename() != null ? file.filename() : "config.ovpn"), file.bytes());
```

Errors: `ApiException` 400 (not active, no VPN), `ApiException` 500 (invalid provider answer).

## changeProtocol

Switches the proxy to another protocol, at most twice per order. Credentials or even the proxy may change: apply the `to` values.

```java
ProtocolChange changeProtocol(long id, String protocol)
```

`ProtocolChange`: `id()`, `orderId()`, `changes()` (`Map<String, Change>`, keys `protocol`, `login`, `password`, `host`, `port`, `proxy_id`), `createdAt()`, `updatedAt()`. `Change`: `from()`, `to()` as strings (numbers in decimal).

```java
Map<String, Change> changes = client.orders().changeProtocol(id, "socks5").changes();
```

Errors: `ApiException` 400 `Protocol change is not available.`, `RateLimitException` (a change in progress, `getRetryAfter()` `null`), `ValidationException`.

## recover

Queues a recovery of a non-working private proxy: health check, reboot, check again and, with `replaceAllowed`, a replacement.

```java
ProxyRecovery recover(long id, boolean replaceAllowed)
```

`ProxyRecovery`: `id()`, `orderId()`, `replaceAllowed()`, `state()`, `precheck()`, `reboot()`, `postcheck()`, `replace()`, `replaceChanges()`, `status()`, `ticketId()`, `availableIn()`, `createdAt()`, `updatedAt()`. `status()` is `null` while in progress.

```java
ProxyRecovery recovery = client.orders().recover(id, false);
```

Errors: `ApiException` 400 `Recovery is not supported.` / `Order is not on sale`, `RateLimitException` (the previous recovery is not finished, or the reboot interval).

## recovery

A recovery; poll it until `status()` is not `null`.

```java
ProxyRecovery recovery(long recoveryId)
```

```java
String status = client.orders().recovery(7).status();
```

Errors: `NotFoundException` `ProxyRecovery not found.`.

## feedback

Creates the order feedback, or updates it; `null` fields keep their values.

```java
Feedback feedback(long id, Boolean rating, String review)
```

`Feedback`: `id()`, `orderId()`, `rating()`, `review()`, `createdAt()`, `updatedAt()`. `review` is 4–255 characters.

```java
client.orders().feedback(id, true, "Stable and fast");
```

Errors: `ValidationException`.
