package ru.onlinesim.onlineproxy;

/** A downloaded VPN configuration ({@code orders().vpnConfig}). */
public final class VpnConfig {
    private final String contentType;
    private final String filename;
    private final byte[] bytes;

    VpnConfig(String contentType, String filename, byte[] bytes) {
        this.contentType = contentType;
        this.filename = filename;
        this.bytes = bytes.clone();
    }

    /** @return {@code text/plain} ({@code .ovpn}) or {@code application/zip}, without parameters */
    public String contentType() {
        return contentType;
    }

    /** @return the file name from {@code Content-Disposition}, e.g. {@code config.ovpn}; {@code null} when absent */
    public String filename() {
        return filename;
    }

    /** @return the file content (a copy) */
    public byte[] bytes() {
        return bytes.clone();
    }

    @Override
    public String toString() {
        return "VpnConfig{" + contentType + ", " + filename + ", " + bytes.length + " bytes}";
    }
}
