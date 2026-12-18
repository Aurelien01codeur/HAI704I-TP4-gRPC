package fr.umontpellier.hai704i.agence;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "agence")
public record AgenceProperties(
        String code,
        String secret,
        long deadlineMs,
        List<HotelCible> hotels
) {
    public record HotelCible(String nom, String host, int port) {}
}
