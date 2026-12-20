package fr.umontpellier.hai704i.comparateur;

import fr.umontpellier.hai704i.agence.contrat.v1.*;
import io.grpc.*;
import io.grpc.stub.MetadataUtils;
import io.grpc.stub.StreamObserver;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class ComparateurClient implements AutoCloseable {

    public record AgenceCible(String nom, String host, int port) {}

    private final List<AgenceCible> agences;
    private final long deadlineMs;
    private final Map<String, ManagedChannel> canaux = new ConcurrentHashMap<>();
    private final Map<String, String> agenceParCleOffre = new ConcurrentHashMap<>();
    private static final Metadata.Key<String> CORRELATION_ID =
            Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER);

    public ComparateurClient(List<AgenceCible> agences, long deadlineMs) {
        this.agences = List.copyOf(agences);
        this.deadlineMs = deadlineMs;
    }

    public List<OffreVue> rechercherEnFlux(
            String ville,
            String dateArrivee,
            String dateDepart,
            int personnes,
            Consumer<OffreVue> onOffre,
            Consumer<IncidentAgence> onIncident
    ) {
        List<OffreVue> toutes = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(agences.size());
        ExecutorService exec = Executors.newCachedThreadPool();

        for (AgenceCible cible : agences) {
            exec.submit(() -> {
                try {
                    ManagedChannel ch = canalPour(cible);
                    String corrId = java.util.UUID.randomUUID().toString().substring(0, 8);
                    Metadata headers = new Metadata();
                    headers.put(CORRELATION_ID, corrId);
                    AgenceServiceGrpc.AgenceServiceStub stub = AgenceServiceGrpc.newStub(ch)
                            .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                            .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS);
                    ChercherOffresRequest req = ChercherOffresRequest.newBuilder()
                            .setVille(ville)
                            .setDateArrivee(dateArrivee)
                            .setDateDepart(dateDepart)
                            .setPersonnes(personnes)
                            .build();
                    CountDownLatch appelFini = new CountDownLatch(1);
                    stub.rechercherOffres(req, new StreamObserver<>() {
                        @Override
                        public void onNext(EvenementRecherche ev) {
                            if (ev.hasOffre()) {
                                OffreAgence o = ev.getOffre();
                                OffreVue vue = new OffreVue(
                                        o.getCleOffre(), o.getCodeAgence(), o.getNomHotel(),
                                        o.getVille(), o.getEtoiles(), o.getTypeChambre(),
                                        o.getPrixTotalCentimes(), o.getDevise(), o.getPhotoDisponible()
                                );
                                agenceParCleOffre.put(vue.cleOffre(), cible.nom());
                                toutes.add(vue);
                                if (onOffre != null) {
                                    onOffre.accept(vue);
                                }
                            } else if (ev.hasIncident()) {
                                IncidentHotel inc = ev.getIncident();
                                IncidentAgence vueInc = new IncidentAgence(
                                        cible.nom() + "/" + inc.getHotel(), inc.getCategorie(), inc.getDetail()
                                );
                                if (onIncident != null) {
                                    onIncident.accept(vueInc);
                                }
                            }
                        }

                        @Override
                        public void onError(Throwable t) {
                            Status st = Status.fromThrowable(t);
                            if (onIncident != null) {
                                onIncident.accept(new IncidentAgence(cible.nom(), st.getCode().name(), st.getDescription()));
                            }
                            appelFini.countDown();
                        }

                        @Override
                        public void onCompleted() {
                            appelFini.countDown();
                        }
                    });
                    appelFini.await(deadlineMs + 1000L, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            latch.await(deadlineMs + 2000L, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            exec.shutdownNow();
        }

        return toutes.stream()
                .sorted(Comparator.comparingLong(OffreVue::prixCentimes))
                .toList();
    }

    public String reserver(String cleOffre, String idRequete, String arrivee, String depart, int personnes, String nom, String prenom) {
        String nomAgence = agenceParCleOffre.get(cleOffre);
        AgenceCible cible = agences.stream().filter(a -> a.nom().equals(nomAgence)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Agence inconnue pour l'offre " + cleOffre));
        AgenceServiceGrpc.AgenceServiceBlockingStub stub = AgenceServiceGrpc.newBlockingStub(canalPour(cible))
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS);
        ReserverAgenceResponse resp = stub.reserver(ReserverAgenceRequest.newBuilder()
                .setIdRequete(idRequete)
                .setCleOffre(cleOffre)
                .setDateArrivee(arrivee)
                .setDateDepart(depart)
                .setPersonnes(personnes)
                .setClientNom(nom)
                .setClientPrenom(prenom)
                .build());
        return resp.getReference();
    }

    public ConsulterOffreAgenceResponse consulterOffre(String cleOffre) {
        String nomAgence = agenceParCleOffre.get(cleOffre);
        AgenceCible cible = agences.stream().filter(a -> a.nom().equals(nomAgence)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Agence inconnue pour l'offre " + cleOffre));
        AgenceServiceGrpc.AgenceServiceBlockingStub stub = AgenceServiceGrpc.newBlockingStub(canalPour(cible))
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS);
        return stub.consulterOffre(ConsulterOffreAgenceRequest.newBuilder()
                .setCleOffre(cleOffre)
                .build());
    }

    private ManagedChannel canalPour(AgenceCible cible) {
        return canaux.computeIfAbsent(cible.nom(), k ->
                ManagedChannelBuilder.forAddress(cible.host(), cible.port()).usePlaintext().build());
    }

    @Override
    public void close() {
        var channels = java.util.List.copyOf(canaux.values());
        channels.forEach(ManagedChannel::shutdown);
        for (ManagedChannel ch : channels) {
            try {
                if (!ch.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)) {
                    ch.shutdownNow();
                }
            } catch (InterruptedException e) {
                ch.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    public java.nio.file.Path telechargerPhoto(String cleOffre, java.nio.file.Path destination) throws Exception {
        String nomAgence = agenceParCleOffre.get(cleOffre);
        AgenceCible cible = agences.stream().filter(a -> a.nom().equals(nomAgence)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Agence inconnue pour l'offre " + cleOffre));
        AgenceServiceGrpc.AgenceServiceBlockingStub stub = AgenceServiceGrpc.newBlockingStub(canalPour(cible))
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS);
        java.util.Iterator<MorceauPhotoAgence> flux = stub.telechargerPhoto(
                TelechargerPhotoAgenceRequest.newBuilder().setCleOffre(cleOffre).build()
        );
        if (destination.getParent() != null) {
            java.nio.file.Files.createDirectories(destination.getParent());
        }
        try (java.io.OutputStream out = java.nio.file.Files.newOutputStream(destination)) {
            while (flux.hasNext()) {
                MorceauPhotoAgence m = flux.next();
                m.getContenu().writeTo(out);
            }
        }
        return destination;
    }
}
