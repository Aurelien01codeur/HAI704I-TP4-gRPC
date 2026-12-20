package fr.umontpellier.hai704i.hotel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReservationIdempotencePersistenceTest {

    @TempDir
    Path tempDir;

    @Test
    void rejeuMemeIdRequeteEtSurvieApresRedemarrageH2() {
        String jdbcUrl = "jdbc:h2:file:" + tempDir.resolve("hotel-a3").toAbsolutePath() + ";AUTO_SERVER=FALSE";
        String idRequete = "REQ-A3-" + UUID.randomUUID();
        String refPremiere = "RES-H1-" + UUID.randomUUID().toString().substring(0, 8);

        try (ConfigurableApplicationContext ctx1 = new SpringApplicationBuilder(HotelApplication.class)
                .properties(
                        "spring.datasource.url=" + jdbcUrl,
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
                        "spring.jpa.hibernate.ddl-auto=update",
                        "spring.grpc.server.port=0",
                        "grpc.server.port=0"
                )
                .run()) {
            ReservationRepository repo = ctx1.getBean(ReservationRepository.class);
            assertTrue(repo.findByCodeAgenceAndIdRequete("AG1", idRequete).isEmpty());

            repo.saveAndFlush(new ReservationEntity(
                    refPremiere, "AG1", idRequete, "OFFRE-1",
                    LocalDate.of(2027, 5, 10),
                    LocalDate.of(2027, 5, 12),
                    2, "Silga", "Aurelien", 18000L, "EUR", "CONFIRMEE"
            ));
            assertEquals(refPremiere, repo.findByCodeAgenceAndIdRequete("AG1", idRequete).orElseThrow().getReference());
        }

        try (ConfigurableApplicationContext ctx2 = new SpringApplicationBuilder(HotelApplication.class)
                .properties(
                        "spring.datasource.url=" + jdbcUrl,
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
                        "spring.jpa.hibernate.ddl-auto=update",
                        "spring.grpc.server.port=0",
                        "grpc.server.port=0"
                )
                .run()) {
            ReservationRepository repo2 = ctx2.getBean(ReservationRepository.class);
            var relue = repo2.findByCodeAgenceAndIdRequete("AG1", idRequete);
            assertTrue(relue.isPresent());
            assertEquals(refPremiere, relue.get().getReference());
        }
    }
}
