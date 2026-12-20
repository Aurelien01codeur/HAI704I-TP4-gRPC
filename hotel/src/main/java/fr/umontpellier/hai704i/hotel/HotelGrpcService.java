package fr.umontpellier.hai704i.hotel;

import com.google.protobuf.ByteString;
import fr.umontpellier.hai704i.hotel.contrat.v1.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
                .setTarifPartenaire(Montant.newBuilder().setCentimes(props.tarifBaseCentimes()).setDevise(props.devise()))
                .setPhotoDisponible(true)
                .build();
        this.offres = Map.of(std.getIdentifiant(), std);
    }

    private HotelProperties.PartenaireConfig partenaireCourant(boolean ecriture) {
        HotelProperties.PartenaireConfig p = AgenceAuthInterceptor.PARTENAIRE_CTX.get();
        if (p == null) {
            throw Status.UNAUTHENTICATED.withDescription("Contexte partenaire absent").asRuntimeException();
        }
        if (ecriture && !p.autoriseReservation()) {
            throw Status.PERMISSION_DENIED.withDescription("Agence non autorisee a reserver").asRuntimeException();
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
            OffreResume adaptee = offre.toBuilder()
                    .setTarifPartenaire(Montant.newBuilder().setCentimes(tarifPartenaire(p)).setDevise(props.devise()))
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

    @Override
    public void creerReservation(CreerReservationRequest req, StreamObserver<CreerReservationResponse> obs) {
        try {
            HotelProperties.PartenaireConfig p = partenaireCourant(true);
            Sejour sejour = req.getSejour();
            if (req.getIdRequete().isBlank() || req.getIdentifiantOffre().isBlank()
                    || req.getClientNom().isBlank() || req.getClientPrenom().isBlank()
                    || sejour.getDateArrivee().isBlank() || sejour.getDateDepart().isBlank()) {
                obs.onError(Status.INVALID_ARGUMENT.withDescription("Champs obligatoires manquants").asRuntimeException());
                return;
            }
            int personnes = Math.max(1, sejour.getPersonnes());
            LocalDate arrivee, depart;
            try {
                arrivee = LocalDate.parse(sejour.getDateArrivee());
                depart = LocalDate.parse(sejour.getDateDepart());
            } catch (DateTimeParseException e) {
                obs.onError(Status.INVALID_ARGUMENT.withDescription("Format de date attendu: YYYY-MM-DD").asRuntimeException());
                return;
            }
            if (!depart.isAfter(arrivee)) {
                obs.onError(Status.INVALID_ARGUMENT.withDescription("date_depart doit etre posterieure a date_arrivee").asRuntimeException());
                return;
            }
            var existante = reservationRepo.findByCodeAgenceAndIdRequete(p.code(), req.getIdRequete());
            if (existante.isPresent()) {
                obs.onNext(toCreerResponse(existante.get()));
                obs.onCompleted();
                return;
            }
            OffreResume offre = offres.get(req.getIdentifiantOffre());
            if (offre == null) {
                obs.onError(Status.NOT_FOUND.withDescription("Offre introuvable : " + req.getIdentifiantOffre()).asRuntimeException());
                return;
            }
            if (reservationRepo.existsChevauchement(offre.getIdentifiant(), arrivee, depart)) {
                obs.onError(Status.FAILED_PRECONDITION.withDescription("Chevauchement de dates").asRuntimeException());
                return;
            }
            long nuits = ChronoUnit.DAYS.between(arrivee, depart);
            long montantTotal = tarifPartenaire(p) * nuits;
            String ref = "RES-" + props.code() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            ReservationEntity saved = reservationRepo.save(new ReservationEntity(
                    ref, p.code(), req.getIdRequete(), offre.getIdentifiant(),
                    arrivee, depart, personnes, req.getClientNom(), req.getClientPrenom(),
                    montantTotal, props.devise(), "CONFIRMEE"
            ));
            obs.onNext(toCreerResponse(saved));
            obs.onCompleted();
        } catch (RuntimeException e) {
            obs.onError(e);
        }
    }

    @Override
    public void annulerReservation(AnnulerReservationRequest req, StreamObserver<AnnulerReservationResponse> obs) {
        try {
            HotelProperties.PartenaireConfig p = partenaireCourant(true);
            ReservationEntity entity = reservationRepo.findByReference(req.getReference())
                    .orElseThrow(() -> Status.NOT_FOUND.withDescription("Reservation introuvable").asRuntimeException());
            if (!entity.getCodeAgence().equals(p.code())) {
                obs.onError(Status.PERMISSION_DENIED.withDescription("Reservation d'une autre agence").asRuntimeException());
                return;
            }
            if (!"ANNULEE".equals(entity.getStatut())) {
                entity.setStatut("ANNULEE");
                reservationRepo.save(entity);
            }
            obs.onNext(AnnulerReservationResponse.newBuilder()
                    .setReference(entity.getReference())
                    .setStatut(entity.getStatut())
                    .build());
            obs.onCompleted();
        } catch (RuntimeException e) {
            obs.onError(e);
        }
    }

    @Override
    public StreamObserver<DisponibiliteSaisonItem> publierDisponibilitesSaison(
            StreamObserver<PublierDisponibilitesResponse> responseObserver) {
        return new StreamObserver<>() {
            private int lotsRecus = 0;
            private int chambresTotales = 0;
            private boolean erreur = false;

            @Override
            public void onNext(DisponibiliteSaisonItem item) {
                if (erreur) {
                    return;
                }
                if (item.getChambresDisponibles() < 0 || item.getTarifCentimes() < 0) {
                    erreur = true;
                    responseObserver.onError(Status.INVALID_ARGUMENT
                            .withDescription("Chambres ou tarif negatif dans le flux saisonnier")
                            .asRuntimeException());
                    return;
                }
                lotsRecus++;
                chambresTotales += item.getChambresDisponibles();
            }

            @Override
            public void onError(Throwable t) {
                erreur = true;
            }

            @Override
            public void onCompleted() {
                if (erreur) {
                    return;
                }
                if (lotsRecus == 0) {
                    responseObserver.onError(Status.INVALID_ARGUMENT
                            .withDescription("Flux saisonnier vide")
                            .asRuntimeException());
                    return;
                }
                responseObserver.onNext(PublierDisponibilitesResponse.newBuilder()
                        .setCodeHotel(props.code())
                        .setLotsRecus(lotsRecus)
                        .setChambresTotalesPubliees(chambresTotales)
                        .setStatut("PUBLIE")
                        .build());
                responseObserver.onCompleted();
            }
        };
    }

    private CreerReservationResponse toCreerResponse(ReservationEntity e) {
        return CreerReservationResponse.newBuilder()
                .setReference(e.getReference())
                .setStatut(e.getStatut())
                .setMontantTotal(Montant.newBuilder().setCentimes(e.getMontantCentimes()).setDevise(e.getDevise()))
                .setVersion(1L)
                .build();
    }
}
