---
title: Account
description: Money and bonus balances, purchase check, rental periods and the service fee — client.account().
navigation:
  order: 4
---

All methods can throw `AuthException`, `BannedException`, `RateLimitException` and `TransportException`.

## payment

Money and bonus balances.

```java
Balances payment()
```

`Balances`: `payment()` and `bonus()`, each `null` until it exists. `Payment`: `id()`, `idUser()`, `spent()`, `incomeUsd()`, `incomeNow()`, `createdAt()`, `updatedAt()`, `balance()` — the amounts are JSON **numbers** here, unlike everywhere else, and come back as `BigDecimal`. `Bonus`: `id()`, `userId()`, `balance()` (a decimal string), `createdAt()`, `updatedAt()`. For the money balance as a string use [`client().balance()`](/client#balance).

```java
Balances balances = client.account().payment();
```

## checkBalance

Whether the balances cover `count` proxies at `price` each, and how the payment would be split (bonus balance first).

```java
BalanceCheck checkBalance(String price, int count)
```

| Param | Type | Description |
|---|---|---|
| `price` | `String` | Price of one proxy, USD. |
| `count` | `int` | 1–10. |

`BalanceCheck`: `enough()`, `lack()`, `bonusUsage()`, `bonusLeft()`, `bonusCredit()`, `balanceUsage()`, `balanceLeft()`, amounts as decimal strings.

```java
BalanceCheck check = client.account().checkBalance("2.50", 3);
if (!check.enough()) System.out.println("short by " + check.lack());
```

Errors: `ValidationException`, `ApiException` with status 200 for a billing error (`Payment not found!`).

## periods

Rental periods in days. Deprecated by the server: prefer [`sale().pools()`](/sale#pools).

```java
List<Integer> periods()
```

```java
List<Integer> periods = client.account().periods(); // [1, 7, 14, 30]
```

## fee

The service fee included in catalog prices: `percent()` of the price, at least `min()`. Purchases below `min()` are refused.

```java
Fee fee()
```

`Fee`: `percent()` (`BigDecimal`, a JSON number), `min()` (decimal string).

```java
Fee fee = client.account().fee();
```
