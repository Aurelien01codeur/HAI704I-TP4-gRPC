package fr.umontpellier.hai704i.hotel;

import com.google.protobuf.ByteString;
import fr.umontpellier.hai704i.hotel.contrat.v1.*;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class HotelGrpcService extends HotelServiceGrpc.HotelServiceImplBase {

    private static final Metadata.Key<String> AGENCE_ID_KEY =
            Metadata.Key.of("x-agence-id", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> AGENCE_SECRET_KEY =
            Metadata.Key.of("x-agence-secret", Metadata.ASCII_STRING_MARSHALLER);

    private final HotelProperties props;
    private final ReservationRepository reservationRepo;
    private final Map<String, OffreResume> offres;

    public HotelGrpcService(HotelProperties props, ReservationRepository reservationRepo) {
        this.props = props;
        this.reservationRepo = reservationRepo;
        OffreResume std = OffreResume.newBuilder()
                .setIdentifiant(props.code() + "-STD")
                .setCodeHotel(props.code())
                .setNomHotel(props.nom())
                .setVille(props.ville())
                .setEtoiles(props.etoiles())
                .setTypeChambre("STANDARD")
                .setNombreLits(2)
                .setTarifPartenaire(Montant.newBuilder()
                        .setCentimes(props.tarifBaseCentimes())
                        .setDevise(props.devise())
                        .build())
                .setPhotoDisponible(true)
                .build();
        this.offres = Map.of(std.getIdentifiant(), std);
    }

    private HotelProperties.PartenaireConfig verifierAgence(Metadata headers, boolean ecriture) {
        String code = headers == null ? null : headers.get(AGENCE_ID_KEY);
        String secret = headers == null ? null : headers.get(AGENCE_SECRET_KEY);
        if (code == null || code.isBlank() || secret == null || secret.isBlank()) {
            throw Status.UNAUTHENTICATED.withDescription("Identite ou secret d'agence manquant").asRuntimeException();
        }
        List<HotelProperties.PartenaireConfig> partenaires =
                props.partenaires() == null ? List.of() : props.partenaires();
        HotelProperties.PartenaireConfig partenaire = partenaires.stream()
                .filter(p -> p.code().equals(code) && p.secret().equals(secret))
                .findFirst()
                .orElseThrow(() -> Status.UNAUTHENTICATED
                        .withDescription("Agence inconnue ou secret invalide")
                        .asRuntimeException());
        if (ecriture && !partenaire.autoriseReservation()) {
            throw Status.PERMISSION_DENIED
                    .withDescription("Agence non autorisee a reserver")
                    .asRuntimeException();
        }
        return partenaire;
    }

    private long tarifPartenaire(HotelProperties.PartenaireConfig p) {
        return Math.round(props.tarifBaseCentimes() * (p.pourcentageTarif() / 100.0));
    }

    @Override
    public void rechercherOffres(RechercherOffresRequest req, StreamObserver<RechercherOffresResponse> obs) {
        try {
            HotelProperties.PartenaireConfig p = verifierAgence(new Metadata(), false);
            if (req.getVille().isBlank()) {
                obs.onError(Status.INVALID_ARGUMENT.withDescription("La ville est obligatoire").asRuntimeException());
                return;
            }
            long tarif = tarifPartenaire(p);
            List<OffreResume> res = offres.values().stream()
                    .filter(o -> o.getVille().equalsIgnoreCase(req.getVille().trim()))
                    .map(o -> o.toBuilder()
                            .setTarifPartenaire(Montant.newBuilder().setCentimes(tarif).setDevise(props.devise()))
                            .build())
                    .filter(o -> !req.hasPrixMaxCentimes() || o.getTarifPartenaire().getCentimes() <= req.getPrixMaxCentimes())
                    .toList();
            obs.onNext(RechercherOffresResponse.newBuilder().addAllOffres(res).build());
            obs.onCompleted();
        } catch (RuntimeException e) {
            obs.onError(e);
        }
    }

    @Override
    public void consulterOffre(ConsulterOffreRequest req, StreamObserver<ConsulterOffreResponse> obs) {
        OffreResume offre = offres.get(req.getIdentifiant());
        if (offre == null) {
            obs.onError(Status.NOT_FOUND.withDescription("Offre introuvable : " + req.getIdentifiant()).asRuntimeException());
            return;
        }
        obs.onNext(ConsulterOffreResponse.newBuilder()
                .setOffre(offre)
                .setDescription("Chambre " + offre.getTypeChambre() + " - " + offre.getNomHotel())
                .setVersion(1L)
                .build());
        obs.onCompleted();
    }

    @Override
    public void telechargerPhoto(TelechargerPhotoRequest req, StreamObserver<MorceauPhoto> obs) {
        if (!offres.containsKey(req.getIdentifiant())) {
            obs.onError(Status.NOT_FOUND.withDescription("Offre introuvable : " + req.getIdentifiant()).asRuntimeException());
            return;
        }
        try (InputStream in = getClass().getResourceAsStream("/photos/chambre-standard.png")) {
            if (in == null) {
                obs.onError(Status.INTERNAL.withDescription("Photo indisponible").asRuntimeException());
                return;
            }
            byte[] all = in.readAllBytes();
            int chunk = 4096, idx = 0;
            for (int pos = 0; pos < all.length; pos += chunk) {
                int len = Math.min(chunk, all.length - pos);
                obs.onNext(MorceauPhoto.newBuilder()
                        .setContenu(ByteString.copyFrom(all, pos, len))
                        .setTypeMedia("image/png")
                        .setIndex(idx++)
                        .setDernier(pos + len >= all.length)
                        .build());
            }
            obs.onCompleted();
        } catch (IOException e) {
            obs.onError(Status.INTERNAL.withDescription("Erreur lecture photo").asRuntimeException());
        }
    }
}
