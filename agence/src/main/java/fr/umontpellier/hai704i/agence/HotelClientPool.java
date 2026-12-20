package fr.umontpellier.hai704i.agence;

import fr.umontpellier.hai704i.hotel.contrat.v1.DisponibiliteSaisonItem;
import fr.umontpellier.hai704i.hotel.contrat.v1.HotelServiceGrpc;
import fr.umontpellier.hai704i.hotel.contrat.v1.PublierDisponibilitesResponse;
import io.grpc.stub.StreamObserver;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import io.grpc.*;
import io.grpc.stub.MetadataUtils;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class HotelClientPool {

    public enum IncidentType { REFUS_METIER, HOTEL_LENT, HOTEL_ARRETE, ERREUR_INCONNUE }
    public record Incident(String hotel, IncidentType type, String detail) {}

    private static final Metadata.Key<String> AGENCE_ID =
            Metadata.Key.of("x-agence-id", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> AGENCE_SECRET =
            Metadata.Key.of("x-agence-secret", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> CORRELATION_ID =
            Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER);

    private final AgenceProperties props;
    private final Map<String, ManagedChannel> canaux = new LinkedHashMap<>();

    public HotelClientPool(AgenceProperties props) {
        this.props = props;
        List<AgenceProperties.HotelCible> cibles =
                props.hotels() == null ? List.of() : props.hotels();
        for (AgenceProperties.HotelCible h : cibles) {
            ManagedChannelBuilder<?> builder = ManagedChannelBuilder.forAddress(h.host(), h.port());
            if (props.tlsEnabled() && props.truststorePath() != null && !props.truststorePath().isBlank()) {
                try {
                    java.security.KeyStore ks = java.security.KeyStore.getInstance("PKCS12");
                    char[] pass = props.truststorePassword() == null ? new char[0] : props.truststorePassword().toCharArray();
                    try (java.io.InputStream in = new java.io.FileInputStream(props.truststorePath())) {
                        ks.load(in, pass);
                    }
                    javax.net.ssl.TrustManagerFactory tmf = javax.net.ssl.TrustManagerFactory.getInstance(
                            javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
                    tmf.init(ks);
                    io.grpc.netty.shaded.io.netty.handler.ssl.SslContext sslCtx = io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts
                            .forClient()
                            .trustManager(tmf)
                            .build();
                    builder = ((io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder) builder)
                            .sslContext(sslCtx);
                } catch (Exception e) {
                    throw new IllegalStateException("Impossible d'initialiser TLS pour " + h.nom(), e);
                }
            } else {
                builder.usePlaintext();
            }
            canaux.put(h.nom(), builder.build());
        }
    }

    public HotelServiceGrpc.HotelServiceBlockingStub stubPour(String nomHotel) {
        ManagedChannel ch = canaux.get(nomHotel);
        Metadata headers = new Metadata();
        headers.put(AGENCE_ID, props.code());
        headers.put(AGENCE_SECRET, props.secret());
        headers.put(CORRELATION_ID, CorrelationContext.currentOrGenerate());
        return HotelServiceGrpc.newBlockingStub(ch)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                .withDeadlineAfter(props.deadlineMs(), TimeUnit.MILLISECONDS);
    }

    public Incident traduireErreur(String hotel, StatusRuntimeException e) {
        Status.Code code = e.getStatus().getCode();
        String desc = e.getStatus().getDescription();
        return switch (code) {
            case UNAUTHENTICATED, PERMISSION_DENIED, INVALID_ARGUMENT, NOT_FOUND, FAILED_PRECONDITION ->
                    new Incident(hotel, IncidentType.REFUS_METIER, code + ": " + desc);
            case DEADLINE_EXCEEDED ->
                    new Incident(hotel, IncidentType.HOTEL_LENT, "Deadline depassee: " + desc);
            case UNAVAILABLE ->
                    new Incident(hotel, IncidentType.HOTEL_ARRETE, "Hotel injoignable: " + desc);
            default ->
                    new Incident(hotel, IncidentType.ERREUR_INCONNUE, code + ": " + desc);
        };
    }

    public PublierDisponibilitesResponse publierDisponibilitesSaison(
            String nomHotel, List<DisponibiliteSaisonItem> lots) {
        ManagedChannel ch = canaux.get(nomHotel);
        if (ch == null) {
            throw new IllegalArgumentException("Hotel inconnu: " + nomHotel);
        }
        Metadata headers = new Metadata();
        headers.put(AGENCE_ID, props.code());
        headers.put(AGENCE_SECRET, props.secret());
        headers.put(CORRELATION_ID, CorrelationContext.currentOrGenerate());

        HotelServiceGrpc.HotelServiceStub asyncStub = HotelServiceGrpc.newStub(ch)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                .withDeadlineAfter(props.deadlineMs(), TimeUnit.MILLISECONDS);

        CompletableFuture<PublierDisponibilitesResponse> future = new CompletableFuture<>();
        java.util.concurrent.atomic.AtomicBoolean fluxClos =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        StreamObserver<DisponibiliteSaisonItem> requestObserver =
                asyncStub.publierDisponibilitesSaison(new StreamObserver<>() {
                    @Override
                    public void onNext(PublierDisponibilitesResponse value) {
                        fluxClos.set(true);
                        future.complete(value);
                    }

                    @Override
                    public void onError(Throwable t) {
                        fluxClos.set(true);
                        future.completeExceptionally(t);
                    }

                    @Override
                    public void onCompleted() {
                        fluxClos.set(true);
                        if (!future.isDone()) {
                            future.completeExceptionally(
                                    new IllegalStateException("Flux termine sans reponse"));
                        }
                    }
                });

        try {
            for (DisponibiliteSaisonItem item : lots) {
                requestObserver.onNext(item);
            }
            requestObserver.onCompleted();
            return future.get(Math.max(props.deadlineMs(), 5000L), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (fluxClos.compareAndSet(false, true)) {
                requestObserver.onError(e);
            }
            throw new IllegalStateException("Publication interrompue", e);
        } catch (ExecutionException e) {
            fluxClos.set(true);
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException("Echec publication saisonniere", e.getCause());
        } catch (TimeoutException e) {
            if (fluxClos.compareAndSet(false, true)) {
                requestObserver.onError(e);
            }
            throw new IllegalStateException("Timeout publication saisonniere", e);
        }
    }

    public List<String> nomsHotels() {
        return List.copyOf(canaux.keySet());
    }

    @PreDestroy
    public void fermer() {
        var channels = List.copyOf(canaux.values());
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

    public void telechargerPhoto(
            String nomHotel,
            String identifiantOffreHotel,
            io.grpc.stub.StreamObserver<fr.umontpellier.hai704i.agence.contrat.v1.MorceauPhotoAgence> clientObserver) {
        ManagedChannel ch = canaux.get(nomHotel);
        if (ch == null) {
            clientObserver.onError(Status.NOT_FOUND
                    .withDescription("Hotel inconnu: " + nomHotel)
                    .asRuntimeException());
            return;
        }
        Metadata headers = new Metadata();
        headers.put(AGENCE_ID, props.code());
        headers.put(AGENCE_SECRET, props.secret());
        headers.put(CORRELATION_ID, CorrelationContext.currentOrGenerate());

        fr.umontpellier.hai704i.hotel.contrat.v1.HotelServiceGrpc.HotelServiceStub asyncStub =
                fr.umontpellier.hai704i.hotel.contrat.v1.HotelServiceGrpc.newStub(ch)
                        .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                        .withDeadlineAfter(props.deadlineMs(), TimeUnit.MILLISECONDS);

        fr.umontpellier.hai704i.hotel.contrat.v1.TelechargerPhotoRequest req =
                fr.umontpellier.hai704i.hotel.contrat.v1.TelechargerPhotoRequest.newBuilder()
                        .setIdentifiant(identifiantOffreHotel)
                        .build();

        asyncStub.telechargerPhoto(req, new io.grpc.stub.StreamObserver<>() {
            @Override
            public void onNext(fr.umontpellier.hai704i.hotel.contrat.v1.MorceauPhoto morceau) {
                if (Context.current().isCancelled()) {
                    return;
                }
                clientObserver.onNext(
                        fr.umontpellier.hai704i.agence.contrat.v1.MorceauPhotoAgence.newBuilder()
                                .setContenu(morceau.getContenu())
                                .setTypeMedia(morceau.getTypeMedia())
                                .setIndex(morceau.getIndex())
                                .setDernier(morceau.getDernier())
                                .build()
                );
            }

            @Override
            public void onError(Throwable t) {
                if (t instanceof StatusRuntimeException sre) {
                    Incident inc = traduireErreur(nomHotel, sre);
                    Status status = switch (inc.type()) {
                        case HOTEL_ARRETE -> Status.UNAVAILABLE;
                        case HOTEL_LENT -> Status.DEADLINE_EXCEEDED;
                        case REFUS_METIER -> sre.getStatus();
                        default -> Status.INTERNAL;
                    };
                    clientObserver.onError(status.withDescription(inc.detail()).asRuntimeException());
                } else {
                    clientObserver.onError(Status.INTERNAL.withDescription(t.getMessage()).asRuntimeException());
                }
            }

            @Override
            public void onCompleted() {
                if (!Context.current().isCancelled()) {
                    clientObserver.onCompleted();
                }
            }
        });
    }
}
