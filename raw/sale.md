# Sale

> Catalog, pools, purchases, batch orders, stock subscriptions and deferred orders — client.sale().

The sale part of the cabinet API (`https://onlineproxy.io/api/v1`). Prices are grouped into pools: one per period, country, type and price. Buy at a pool `price` exactly.

Filters are a [`ProxyFilter`](/client) (lists, empty = any, plus `cityRotation`). The server echoes stored filters as `SaleFilters`: `geoCountry()`, `geoRegion()`, `geoCity()`, `geoOperator()`, `type()`, `protocol()`, `cityRotation()`, every list present.

All methods except `catalog` and `countries` need a token and can throw `AuthException`, `BannedException`, `RateLimitException` (120 requests per minute) and `TransportException`.

## catalog

Public price overview per country. No token needed.

```java
List<CatalogItem> catalog()
```

`CatalogItem`: `country()`, `types()` (`List<TypePrice>`: `type()` `shared`/`private`, `price()`), `periods()` (`List<Period>`: `period()` 1, 7 or 30, `types()`). `price()` is `null` when not in stock.

```java
List<CatalogItem> catalog = client.sale().catalog();
```

## countries

Country codes enabled for the catalog, sorted. No token needed. Not the list of countries in stock.

```java
List<String> countries()
```

```java
List<String> codes = client.sale().countries(); // [AD, AE, …]
```

## pools

Sale pools with the stock at each price.

```java
List<Pool> pools()
List<Pool> pools(ProxyFilter filter, Integer period)
```

`period`: 1, 7, 14 or 30, `null` for any; the filter's `cityRotation` is sent too. `Pool`: `filters()` (`geoCountry()`, `type()`), `count()`, `price()`, `period()`.

```java
List<Pool> pools = client.sale().pools(ProxyFilter.create().geoCountry("DE"), 7);
```

Errors: `ValidationException`.

## offer

What `count` purchases of a pool would get. Here the type is a single value.

```java
Offer offer(String type, ProxyFilter filter, int period, String price, int count)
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
        type
      </code>
    </td>
    
    <td>
      <code>
        String
      </code>
    </td>
    
    <td>
      <code>
        private
      </code>
      
       or <code>
        shared
      </code>
      
      , required. The filter's own <code>
        type
      </code>
      
       list is ignored.
    </td>
  </tr>
  
  <tr>
    <td>
      <code>
        filter
      </code>
    </td>
    
    <td>
      <code>
        ProxyFilter
      </code>
    </td>
    
    <td>
      The other pool filters, or <code>
        null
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
      Days: 1, 7, 14 or 30.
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
      A pool price.
    </td>
  </tr>
  
  <tr>
    <td>
      <code>
        count
      </code>
    </td>
    
    <td>
      <code>
        int
      </code>
    </td>
    
    <td>
      1–10.
    </td>
  </tr>
</tbody>
</table>

`Offer`: `geoCity()`, `geoOperator()` (`List<String>`), `rotate()` (`configurable()`, `freq()`; `null` without rotation), `network()` (`3g`, `4g`, `5g`), `vpn()`, `fingerprintSupported()`.

```java
Offer offer = client.sale().offer("shared", ProxyFilter.create().geoCountry("US"), 7, "5.00", 2);
```

Errors: `ApiException` 400 `No proxies available to order` (no pool at this price or not enough stock), `ValidationException`.

## orderMany

Buys one proxy from a pool and debits the balance (bonus balance first, up to 30 % of the price). Synchronous: returns the created order.

```java
Order orderMany(ProxyFilter filters, int period, String price)
Order orderMany(ProxyFilter filters, int period, String price, Long proxyId, String referrerShopId)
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
      Pool filters, or <code>
        null
      </code>
      
      .
    </td>
  </tr>
  
  <tr>
    <td>
      <code>
        period
      </code>
      
      , <code>
        price
      </code>
    </td>
    
    <td>
      <code>
        int
      </code>
      
      , <code>
        String
      </code>
    </td>
    
    <td>
      The pool's period and exact price.
    </td>
  </tr>
  
  <tr>
    <td>
      <code>
        proxyId
      </code>
      
      , <code>
        referrerShopId
      </code>
    </td>
    
    <td>
      <code>
        Long
      </code>
      
      , <code>
        String
      </code>
    </td>
    
    <td>
      Showcase purchase of a seller's proxy: both together.
    </td>
  </tr>
</tbody>
</table>

```java
Order order = client.sale().orderMany(ProxyFilter.create().geoCountry("DE"), 1, "2.50");
```

Errors: `ApiException` 400 `Insufficient funds.` / `No proxies available to order`, `ApiException` with status 200 for a billing error (`Payment not found!`), `ValidationException`.

## batchOrder

Queues the purchase of 2–10 proxies from one pool. A background job buys them; the created orders carry `batchOrderId()`.

```java
BatchOrder batchOrder(ProxyFilter filters, int period, String price, int count)
```

`BatchOrder`: `id()`, `userId()`, `filters()`, `period()`, `price()`, `count()`, `status()`, `createdAt()`, `updatedAt()`; `status()` is `new` in this answer.

```java
BatchOrder batch = client.sale().batchOrder(ProxyFilter.create().geoCountry("US"), 7, "5.00", 3);
```

Errors: `ApiException` 400 `Insufficient funds.` / `No proxies available to order`, `ApiException` status 200 (billing), `ValidationException`.

## subscribe

E-mail notification once matching proxies are in stock.

```java
Subscription subscribe(ProxyFilter filters, String email)
Subscription subscribe(ProxyFilter filters, Integer period, String email)
```

An identical open subscription is returned unchanged. `Subscription`: `id()`, `userId()`, `email()`, `filters()`, `period()`, `checkAt()`, `satisfiedAt()`, `createdAt()`, `updatedAt()`.

```java
Subscription sub = client.sale().subscribe(ProxyFilter.create().geoCountry("FR"), "me@example.com");
```

Errors: `ApiException` 400 `Proxy in stock` (buy instead), `RateLimitException` with `getRetryAfter()` `null` at 25 subscriptions, `ValidationException`.

## deferredOrders

Your deferred orders, not paginated.

```java
List<DeferredOrder> deferredOrders()
List<DeferredOrder> deferredOrders(String status, Boolean recent)
```

`recent = true` — only those updated within 30 minutes. `status`: `new`, `pending`, `success`, `missing`, `low_balance`, `failed`, `expired`; `null` for any.

```java
List<DeferredOrder> pending = client.sale().deferredOrders("pending", null);
```

## createDeferredOrder

Saves a purchase to run after a balance top-up that references its id. No balance check, no debit now.

```java
DeferredOrder createDeferredOrder(ProxyFilter filters, int period, String price)
DeferredOrder createDeferredOrder(ProxyFilter filters, int period, String price, Long proxyId, String referrerShopId)
```

`DeferredOrder`: `id()`, `userId()`, `paymentOrderId()`, `shopUserId()`, `proxyId()`, `filters()`, `period()`, `price()`, `testAllowReal()`, `status()`, `orderId()`, `createdAt()`, `updatedAt()`.

```java
DeferredOrder deferred = client.sale().createDeferredOrder(ProxyFilter.create().geoCountry("DE"), 30, "40.00");
```

Errors: `ApiException` 400 `No proxies available to order` (no pool at this price), `ValidationException`.
