package fr.umontpellier.hai704i.comparateur;

import fr.umontpellier.hai704i.agence.contrat.v1.*;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ComparateurInProcessTest {

    @Test
    void agregeFluxEtClasseParPrix() throws Exception {
        String nomServeur = InProcessServerBuilder.generateName();
        AgenceServiceGrpc.AgenceServiceImplBase serviceFactice = new AgenceServiceGrpc.AgenceServiceImplBase() {
            @Override
            public void rechercherOffres(ChercherOffresRequest request, StreamObserver<EvenementRecherche> obs) {
                obs.onNext(EvenementRecherche.newBuilder().setOffre(OffreAgence.newBuilder()
                        .setCleOffre("AG1#H1#STD")
                        .setCodeAgence("AG1")
                        .setNomHotel("Hotel 1")
                        .setVille("Montpellier")
                        .setEtoiles(4)
                        .setTypeChambre("Double")
                        .setNombreLits(2)
                        .setPrixTotalCentimes(18000)
                        .setDevise("EUR")
                        .build()).build());
                obs.onNext(EvenementRecherche.newBuilder().setIncident(IncidentHotel.newBuilder()
                        .setHotel("H_ARRETE")
                        .setCategorie("HOTEL_ARRETE")
                        .setDetail("Indisponible")
                        .build()).build());
                obs.onCompleted();
            }
        };

        Server serveur = InProcessServerBuilder.forName(nomServeur)
                .directExecutor()
                .addService(serviceFactice)
                .build()
                .start();
        try {
            var canal = InProcessChannelBuilder.forName(nomServeur).directExecutor().build();
            var stub = AgenceServiceGrpc.newBlockingStub(canal);
            List<Long> prix = new ArrayList<>();
            List<String> incidents = new ArrayList<>();
            Iterator<EvenementRecherche> it = stub.rechercherOffres(ChercherOffresRequest.newBuilder()
                    .setVille("Montpellier")
                    .setDateArrivee("2026-07-10")
                    .setDateDepart("2026-07-12")
                    .setPersonnes(2)
                    .build());
            while (it.hasNext()) {
                EvenementRecherche ev = it.next();
                if (ev.hasOffre()) {
                    prix.add(ev.getOffre().getPrixTotalCentimes());
                }
                if (ev.hasIncident()) {
                    incidents.add(ev.getIncident().getCategorie());
                }
            }
            assertEquals(List.of(18000L), prix);
            assertEquals(List.of("HOTEL_ARRETE"), incidents);
            canal.shutdownNow();
        } finally {
            serveur.shutdownNow();
        }
    }
}
