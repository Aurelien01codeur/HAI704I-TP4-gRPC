package fr.umontpellier.hai704i.hotel;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "hotel")
public record HotelProperties(
        String code,
        String nom,
        String ville,
        int etoiles,
        long tarifBaseCentimes,
        String devise,
        List<PartenaireConfig> partenaires
) {
    public record PartenaireConfig(
            String code,
            String secret,
            int pourcentageTarif,
            boolean autoriseReservation
    ) {
    }
}
