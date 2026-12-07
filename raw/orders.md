# Orders

> Bought orders — list, settings, rotation, credentials, VPN config, protocol change, recovery, feedback — client.orders().

An order is a bought proxy; its `id()` is the proxy `id()` of the [Client API](/client).

`Order`: `id()`, `proxyId()`, `userId()`, `login()`, `password()`, `protocol()`, `host()`, `port()`, `ipVersion()`, `isPrivate()`, `geoCountry()`, `geoRegion()`, `geoCity()`, `geoOperator()`, `rotateIpToken()`, `rotateIpFreq()`, `ipRotatedAt()`, `cityRotation()`, `rotateCityFreq()`, `cityRotatedAt()`, `credentialsChangedAt()`, `credentialsChangeSeenAt()`, `fingerprint()`, `price()`, `fee()`, `income()`, `bonus()`, `prolongPeriod()`, `prolongStatus()`, `prolongOrderId()`, `period()`, `batchOrderId()`, `stopAt()`, `createdAt()`, `updatedAt()`. Money fields are decimal strings.

All methods can throw `AuthException` (401, or 403 for another account's order), `NotFoundException`, `BannedException`, `RateLimitException` and `TransportException`.

## list

Your orders, newest first, 15 per page.

```java
Page<BuyerOrder> list()
Page<BuyerOrder> list(String from, String to, Integer page)
```

<table>
<thead>
  <tr>
    <th>
      Param
    </th>
    
    <th>
      Type
    </th>
    
    <th>
      Description
    </th>
  </tr>
</thead>

<tbody>
  <tr>
    <td>
      <code>
        from
      </code>
      
      , <code>
        to
      </code>
    </td>
    
    <td>
      <code>
        String
      </code>
    </td>
    
    <td>
      Creation time bounds, inclusive, or <code>
        null
      </code>
      
      . Prefer ISO-8601 with an offset: a value without one is read as UTC+3.
    </td>
  </tr>
  
  <tr>
    <td>
      <code>
        page
      </code>
    </td>
    
    <td>
      <code>
        Integer
      </code>
    </td>
    
    <td>
      From 1, or <code>
        null
      </code>
      
      .
    </td>
  </tr>
</tbody>
</table>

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

<table>
<thead>
  <tr>
    <th>
      Setter
    </th>
    
    <th>
      Type
    </th>
    
    <th>
      Description
    </th>
  </tr>
</thead>

<tbody>
  <tr>
    <td>
      <code>
        rotateIpFreq
      </code>
    </td>
    
    <td>
      <code>
        int
      </code>
    </td>
    
    <td>
      Minutes, 0–60; <code>
        0
      </code>
      
       — off.
    </td>
  </tr>
  
  <tr>
    <td>
      <code>
        rotateCityFreq
      </code>
    </td>
    
    <td>
      <code>
        int
      </code>
    </td>
    
    <td>
      Hours: 0, 2, 8, 12 or 24; <code>
        0
      </code>
      
       — off.
    </td>
  </tr>
  
  <tr>
    <td>
      <code>
        prolongPeriod
      </code>
    </td>
    
    <td>
      <code>
        Integer
      </code>
    </td>
    
    <td>
      Auto-renewal period, days; <code>
        null
      </code>
      
       turns it off.
    </td>
  </tr>
</tbody>
</table>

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
