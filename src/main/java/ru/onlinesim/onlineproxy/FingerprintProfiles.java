package ru.onlinesim.onlineproxy;

import java.util.List;

/** TCP-fingerprint profiles of a private proxy ({@code client().fingerprintProfiles}). */
public final class FingerprintProfiles extends Model {
    private List<String> profiles;
    private String current;

    private FingerprintProfiles() {}

    /** @return values accepted by {@code client().setFingerprint} */
    public List<String> profiles() {
        return Json.list(profiles);
    }

    /** @return the current profile; {@code null} — the provider default */
    public String current() {
        return current;
    }
}
