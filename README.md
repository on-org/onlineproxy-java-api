# onlineproxy-java-api

[![Maven Central](https://img.shields.io/maven-central/v/io.github.s00d/onlineproxy-api.svg)](https://central.sonatype.com/artifact/io.github.s00d/onlineproxy-api)
[![CI](https://github.com/on-org/onlineproxy-java-api/actions/workflows/ci.yml/badge.svg)](https://github.com/on-org/onlineproxy-java-api/actions/workflows/ci.yml)

Java client for the [OnlineProxy](https://onlineproxy.io) API: buy mobile proxies, manage and rotate them.
Java 11+, `java.net.http` under the hood, Gson as the only dependency.

```groovy
implementation 'io.github.s00d:onlineproxy-api:1.0.0'
```

```java
import ru.onlinesim.onlineproxy.OnlineProxy;
import ru.onlinesim.onlineproxy.Proxy;
import ru.onlinesim.onlineproxy.ProxyFilter;
import ru.onlinesim.onlineproxy.Tariff;

OnlineProxy client = new OnlineProxy(System.getenv("ONLINEPROXY_KEY"));

System.out.println("balance: " + client.client().balance().balance() + " USD");

ProxyFilter filters = ProxyFilter.create().geoCountry("DE").type("private");
Tariff tariff = client.client().tariffs(filters).get(0);
Proxy proxy = client.client().order(filters, tariff.period(), tariff.price());
System.out.println(proxy.host() + ":" + proxy.port());

if (proxy.rotateIpUrl() != null) client.client().rotate(proxy.rotateIpUrl());
```

## Testing

`MockOnlineProxy` is a built-in offline fake of the API: test your integration without network, token or money.
More in the [testing guide](https://on-org.github.io/onlineproxy-java-api/testing).

```java
import ru.onlinesim.onlineproxy.OnlineProxy;
import ru.onlinesim.onlineproxy.Proxy;
import ru.onlinesim.onlineproxy.ProxyFilter;
import ru.onlinesim.onlineproxy.RateLimitException;
import ru.onlinesim.onlineproxy.mock.MockOnlineProxy;
import ru.onlinesim.onlineproxy.mock.MockOptions;

public class MockExample {
    public static void main(String[] args) {
        MockOnlineProxy mock = new MockOnlineProxy(MockOptions.defaults().balance("10.00"));
        OnlineProxy client = mock.client();

        Proxy proxy = client.client().order(ProxyFilter.create().geoCountry("DE"), 1, "2.50");
        client.client().rotate(proxy.rotateIpUrl());
        try {
            client.client().rotate(proxy.rotateIpUrl());
            throw new AssertionError("expected the 120 s cooldown");
        } catch (RateLimitException e) {
            mock.advanceClock(e.getRetryAfter()); // no sleeping: the mock clock moves
        }
        client.client().rotate(proxy.rotateIpUrl());

        if (!mock.balance().equals("7.50")) throw new AssertionError(mock.balance());
    }
}
```

Documentation: **https://on-org.github.io/onlineproxy-java-api/** · Changes: [CHANGELOG.md](CHANGELOG.md) · License: Apache-2.0
