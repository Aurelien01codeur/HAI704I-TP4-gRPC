package fr.umontpellier.hai704i.agence;

import fr.umontpellier.hai704i.hotel.contrat.v1.HotelServiceGrpc;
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

    private final AgenceProperties props;
    private final Map<String, ManagedChannel> canaux = new LinkedHashMap<>();

    public HotelClientPool(AgenceProperties props) {
        this.props = props;
        List<AgenceProperties.HotelCible> cibles =
                props.hotels() == null ? List.of() : props.hotels();
        for (AgenceProperties.HotelCible h : cibles) {
            ManagedChannel ch = ManagedChannelBuilder.forAddress(h.host(), h.port())
                    .usePlaintext()
                    .build();
            canaux.put(h.nom(), ch);
        }
    }

    public HotelServiceGrpc.HotelServiceBlockingStub stubPour(String nomHotel) {
        ManagedChannel ch = canaux.get(nomHotel);
        Metadata headers = new Metadata();
        headers.put(AGENCE_ID, props.code());
        headers.put(AGENCE_SECRET, props.secret());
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
}
