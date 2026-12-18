package fr.umontpellier.hai704i.hotel;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "hotel")
public record HotelProperties(
        String code,
        String nom,
        String ville,
        int etoiles,
        long tarifBaseCentimes,
        String devise
) {
}
