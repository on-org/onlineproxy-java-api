# Client API

> Balance, tariffs, buying one proxy, managing and rotating proxies — client.client().

The Client API (`https://onlineproxy.io/api/client/v1`) is the minimal integration: check prices, buy one proxy, manage it. A proxy here is the same object as an order in [`client.orders()`](/orders): `proxy.id()` works there too.

`ProxyFilter`: an immutable builder — `ProxyFilter.create().geoCountry("DE").type("private")`, with `geoCountry`, `geoRegion`, `geoCity`, `geoOperator`, `type` (`private`, `shared`), `protocol` (`http`, `socks5`) as varargs lists (empty = any value) and `cityRotation(Boolean)`. `filters` and `tariffs` ignore `cityRotation`; `null` means no filter.

`Proxy`: `id()`, `login()`, `password()`, `protocol()`, `host()`, `port()`, `geoCountry()`, `geoCity()`, `geoOperator()`, `isPrivate()`, `rotateIpUrl()`, `rotateIpFreq()`, `rotateIpFreqOptions()`, `cityRotation()`, `rotateCityFreq()`, `startAt()`, `stopAt()`. `login`/`password`/`geoCity`/`geoOperator` may be `null`; `rotateIpUrl` is `null` when the IP cannot be rotated on demand.

All methods can throw `AuthException` (401), `BannedException` (456), `RateLimitException` (429, 60 requests per minute) and `TransportException`.

## balance

Account balance in USD.

```java
Balance balance()
```

`balance()` is a decimal string with 2 decimals, negative when below zero.

```java
String balance = client.client().balance().balance(); // "97.50"
```

## filters

Filter values of the proxies available for purchase under the given filters.

```java
AvailableFilters filters()
AvailableFilters filters(ProxyFilter filter)
```

`AvailableFilters`: `geoCountry()`, `geoRegion()` (`List<String>`, items may be `null`), `geoCity()` (`List<City>`: `geoCity()`, `geoCountry()`), `geoOperator()` (`List<Operator>`: `geoOperator()`, `geoCountry()`), `type()`, `protocol()`. The server may send any list as an object with numeric keys (`{"0": "RU", "2": "BG"}`); the client always returns lists, in order.

```java
List<AvailableFilters.City> cities = client.client().filters(ProxyFilter.create().geoCountry("DE")).geoCity();
```

Errors: `ValidationException` for malformed filters.

## tariffs

Purchase periods under the filters with their current minimum price.

```java
List<Tariff> tariffs()
List<Tariff> tariffs(ProxyFilter filter)
```

`Tariff`: `period()` (days), `price()` (decimal string). Empty when nothing is available. Pass `period` and `price` unchanged to `order`.

```java
List<Tariff> tariffs = client.client().tariffs(ProxyFilter.create().geoCountry("DE").type("private"));
```

## order

Buys one proxy and charges the balance. Not idempotent: each call buys a new proxy.

```java
Proxy order(int period, String price)
Proxy order(ProxyFilter filters, int period, String price)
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
        filters
      </code>
    </td>
    
    <td>
      <code>
        ProxyFilter
      </code>
    </td>
    
    <td>
      <code>
        cityRotation(true)
      </code>
      
       — only proxies with city rotation. Use the same filters as for <code>
        tariffs
      </code>
      
      .
    </td>
  </tr>
  
  <tr>
    <td>
      <code>
        period
      </code>
    </td>
    
    <td>
      <code>
        int
      </code>
    </td>
    
    <td>
      Days, a <code>
        period()
      </code>
      
       of <code>
        tariffs()
      </code>
      
      .
    </td>
  </tr>
  
  <tr>
    <td>
      <code>
        price
      </code>
    </td>
    
    <td>
      <code>
        String
      </code>
    </td>
    
    <td>
      Must equal the current <code>
        price()
      </code>
      
       of that period for the same filters (higher too is refused).
    </td>
  </tr>
</tbody>
</table>

```java
Proxy proxy = client.client().order(ProxyFilter.create().geoCountry("DE"), 1, "2.50");
```

Errors: `ApiException` 400 `No proxies available to order` (nothing matches, or the price is not the current one) or `Low Balance`; `ValidationException` (a missing period).

## proxies

Your proxies, without pagination, in no guaranteed order.

```java
List<Proxy> proxies()
List<Proxy> proxies(Boolean expired)
```

Default: active proxies. `expired = true`: only finished ones (expired or refunded). Proxies of auto-renewal orders that have not started are in neither list.

```java
List<Proxy> active = client.client().proxies();
List<Proxy> finished = client.client().proxies(true);
```

## proxy

One proxy, in any state.

```java
Proxy proxy(long id)
```

```java
Proxy proxy = client.client().proxy(id);
```

Errors: `NotFoundException`, `AuthException` 403 (another account's proxy).

## updateProxy

Changes the automatic IP and city rotation frequency. `0` disables it; `null` keeps the current value.

```java
Proxy updateProxy(long id, Integer rotateIpFreq, Integer rotateCityFreq)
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
        rotateIpFreq
      </code>
    </td>
    
    <td>
      <code>
        Integer
      </code>
    </td>
    
    <td>
      Minutes, 0–60. Non-zero needs <code>
        rotateIpUrl
      </code>
      
      .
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
        Integer
      </code>
    </td>
    
    <td>
      Hours: 0, 2, 8, 12 or 24. Non-zero needs <code>
        cityRotation
      </code>
      
      .
    </td>
  </tr>
</tbody>
</table>

```java
Proxy proxy = client.client().updateProxy(id, 5, null);
```

Errors: `ValidationException` (out of range, unsupported rotation), `ApiException` 400 `Proxy expired.`, `NotFoundException`.

## rotateCity

Queues a change of the proxy server within the same city. Once per 180 s per proxy.

```java
void rotateCity(long id)
```

```java
client.client().rotateCity(id);
```

Errors: `RateLimitException` (cooldown; `getRetryAfter()` holds the seconds left), `ApiException` 400 (no city rotation, or not active).

## fingerprintProfiles

TCP-fingerprint profiles a private proxy supports, and the current one.

```java
FingerprintProfiles fingerprintProfiles(long id)
```

`FingerprintProfiles`: `profiles()` (`List<String>`), `current()` (may be `null`).

```java
FingerprintProfiles fp = client.client().fingerprintProfiles(id);
```

Errors: `ApiException` 400 `Provider doesn't support fingerprint.` (shared proxy or provider without fingerprints).

## setFingerprint

Sets the TCP-fingerprint profile, or resets it to the provider default with `null`.

```java
void setFingerprint(long id, String value)
```

```java
client.client().setFingerprint(id, "Windows 7");
client.client().setFingerprint(id, null);
```

Errors: `ValidationException` (`Invalid fingerprint value.`), `ApiException` 400 (not active, provider error).

## rotate

Queues an IP rotation of the proxy. Once per 120 s per proxy. Authorized by the proxy's rotation token, not by the API token: no `Authorization` header is sent.

```java
void rotate(String tokenOrUrl)
```

Pass the whole `rotateIpUrl()` or its `token` value. Anyone with that URL can rotate the IP: keep it secret.

```java
Proxy proxy = client.client().proxy(id);
if (proxy.rotateIpUrl() != null) client.client().rotate(proxy.rotateIpUrl());
```

A normal return means the rotation is queued, not done. Errors: `RateLimitException` (cooldown), `ApiException` 400 `Proxy expired or doesn't exist.`, `ValidationException` (a missing or malformed token).
