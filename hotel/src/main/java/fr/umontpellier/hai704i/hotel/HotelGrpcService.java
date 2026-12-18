package fr.umontpellier.hai704i.hotel;

import com.google.protobuf.ByteString;
import fr.umontpellier.hai704i.hotel.contrat.v1.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class HotelGrpcService extends HotelServiceGrpc.HotelServiceImplBase {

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

    private HotelProperties.PartenaireConfig partenaireCourant(boolean ecriture) {
        HotelProperties.PartenaireConfig p = AgenceAuthInterceptor.PARTENAIRE_CTX.get();
        if (p == null) {
            throw Status.UNAUTHENTICATED
                    .withDescription("Contexte partenaire absent")
                    .asRuntimeException();
        }
        if (ecriture && !p.autoriseReservation()) {
            throw Status.PERMISSION_DENIED
                    .withDescription("Agence non autorisee a reserver")
                    .asRuntimeException();
        }
        return p;
    }

    private long tarifPartenaire(HotelProperties.PartenaireConfig p) {
        return Math.round(props.tarifBaseCentimes() * (p.pourcentageTarif() / 100.0));
    }

    @Override
    public void rechercherOffres(RechercherOffresRequest req, StreamObserver<RechercherOffresResponse> obs) {
        try {
            HotelProperties.PartenaireConfig p = partenaireCourant(false);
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
        try {
            HotelProperties.PartenaireConfig p = partenaireCourant(false);
            OffreResume offre = offres.get(req.getIdentifiant());
            if (offre == null) {
                obs.onError(Status.NOT_FOUND.withDescription("Offre introuvable : " + req.getIdentifiant()).asRuntimeException());
                return;
            }
            long tarif = tarifPartenaire(p);
            OffreResume adaptee = offre.toBuilder()
                    .setTarifPartenaire(Montant.newBuilder().setCentimes(tarif).setDevise(props.devise()))
                    .build();
            obs.onNext(ConsulterOffreResponse.newBuilder()
                    .setOffre(adaptee)
                    .setDescription("Chambre " + offre.getTypeChambre() + " - " + offre.getNomHotel())
                    .setVersion(1L)
                    .build());
            obs.onCompleted();
        } catch (RuntimeException e) {
            obs.onError(e);
        }
    }

    @Override
    public void telechargerPhoto(TelechargerPhotoRequest req, StreamObserver<MorceauPhoto> obs) {
        try {
            partenaireCourant(false);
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
        } catch (RuntimeException e) {
            obs.onError(e);
        }
    }
}
