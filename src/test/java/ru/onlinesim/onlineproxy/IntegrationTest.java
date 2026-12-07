package ru.onlinesim.onlineproxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Opt-in integration test against a LOCAL backend, read-only calls only. Skipped unless both are set:
 * {@code ONLINEPROXY_IT_BASE=http://onlinesim-mobile-proxy-reseller.test/api/ ONLINEPROXY_IT_KEY=<token>}. A non-local
 * host is refused.
 */
@EnabledIfEnvironmentVariable(named = "ONLINEPROXY_IT_BASE", matches = ".+")
@EnabledIfEnvironmentVariable(named = "ONLINEPROXY_IT_KEY", matches = ".+")
class IntegrationTest {
    static final String BASE = System.getenv("ONLINEPROXY_IT_BASE");
    static final String KEY = System.getenv("ONLINEPROXY_IT_KEY");
    static Transport transport;
    static OnlineProxy client;

    @BeforeAll
    static void setUp() throws Exception {
        String host = URI.create(BASE).getHost();
        if (host == null
                || !(host.equals("localhost")
                        || host.equals("127.0.0.1")
                        || host.endsWith(".test")
                        || host.endsWith(".localhost"))) {
            throw new IllegalStateException("refusing non-local integration host " + host);
        }
        transport =
                new HttpTransport(HttpClient.newBuilder().sslContext(trustAll()).build());
        client = OnlineProxy.builder()
                .apiKey(KEY)
                .baseUrl(BASE)
                .transport(transport)
                .build();
    }

    /** Test-only: local backends use a self-signed certificate. Never part of the SDK API. */
    private static SSLContext trustAll() throws Exception {
        TrustManager trustAll = new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {}

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {}

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, new TrustManager[] {trustAll}, new SecureRandom());
        return ctx;
    }

    @Test
    void balance() {
        assertTrue(client.client().balance().balance().matches("^-?\\d+\\.\\d{2}$"));
    }

    @Test
    void filtersEveryListIsAList() {
        AvailableFilters f = client.client().filters();
        assertNotNull(f.geoCountry());
        assertNotNull(f.geoCity());
        assertNotNull(f.protocol());
    }

    @Test
    void tariffs() {
        for (Tariff t : client.client().tariffs()) assertTrue(t.price().matches("^\\d+\\.\\d{2}$"));
    }

    @Test
    void proxies() {
        assertNotNull(client.client().proxies());
    }

    @Test
    void ordersList() {
        assertEquals(15, client.orders().list().meta().perPage());
    }

    @Test
    void accountPaymentPeriodsFee() {
        assertNotNull(client.account().payment());
        assertNotNull(client.account().periods());
        assertNotNull(client.account().fee().percent());
    }

    @Test
    void saleCatalogAndCountriesWithoutAToken() {
        OnlineProxy anon =
                OnlineProxy.builder().baseUrl(BASE).transport(transport).build();
        assertNotNull(anon.sale().catalog());
        assertNotNull(anon.sale().countries());
    }

    @Test
    void aWrongTokenIsAuthException() {
        OnlineProxy bad = OnlineProxy.builder()
                .apiKey("0|wrong")
                .baseUrl(BASE)
                .transport(transport)
                .build();
        assertThrows(AuthException.class, () -> bad.client().balance());
    }
}
