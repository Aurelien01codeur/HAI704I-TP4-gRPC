package fr.umontpellier.hai704i.agence;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "agence")
public class AgenceProperties {
    private String code;
    private String secret;
    private long deadlineMs = 1500L;
    private List<HotelCible> hotels = new ArrayList<>();
    private boolean tlsEnabled;
    private String truststorePath = "";
    private String truststorePassword = "";

    public AgenceProperties() {}

    public AgenceProperties(
            String code,
            String secret,
            long deadlineMs,
            List<HotelCible> hotels,
            boolean tlsEnabled,
            String truststorePath,
            String truststorePassword
    ) {
        this.code = code;
        this.secret = secret;
        this.deadlineMs = deadlineMs;
        this.hotels = hotels != null ? hotels : new ArrayList<>();
        this.tlsEnabled = tlsEnabled;
        this.truststorePath = truststorePath != null ? truststorePath : "";
        this.truststorePassword = truststorePassword != null ? truststorePassword : "";
    }

    public String code() { return code; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String secret() { return secret; }
    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }

    public long deadlineMs() { return deadlineMs; }
    public long getDeadlineMs() { return deadlineMs; }
    public void setDeadlineMs(long deadlineMs) { this.deadlineMs = deadlineMs; }

    public List<HotelCible> hotels() { return hotels; }
    public List<HotelCible> getHotels() { return hotels; }
    public void setHotels(List<HotelCible> hotels) {
        this.hotels = hotels != null ? hotels : new ArrayList<>();
    }

    public boolean tlsEnabled() { return tlsEnabled; }
    public boolean isTlsEnabled() { return tlsEnabled; }
    public void setTlsEnabled(boolean tlsEnabled) { this.tlsEnabled = tlsEnabled; }

    public String truststorePath() { return truststorePath; }
    public String getTruststorePath() { return truststorePath; }
    public void setTruststorePath(String truststorePath) {
        this.truststorePath = truststorePath != null ? truststorePath : "";
    }

    public String truststorePassword() { return truststorePassword; }
    public String getTruststorePassword() { return truststorePassword; }
    public void setTruststorePassword(String truststorePassword) {
        this.truststorePassword = truststorePassword != null ? truststorePassword : "";
    }

    public static class HotelCible {
        private String nom;
        private String host;
        private int port;

        public HotelCible() {}

        public HotelCible(String nom, String host, int port) {
            this.nom = nom;
            this.host = host;
            this.port = port;
        }

        public String nom() { return nom; }
        public String getNom() { return nom; }
        public void setNom(String nom) { this.nom = nom; }

        public String host() { return host; }
        public String getHost() { return host; }
        public void setHost(String host) { this.host = host; }

        public int port() { return port; }
        public int getPort() { return port; }
        public void setPort(int port) { this.port = port; }
    }
}
