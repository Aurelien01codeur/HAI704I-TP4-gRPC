package fr.umontpellier.hai704i.agence;

import fr.umontpellier.hai704i.agence.contrat.v1.*;
import fr.umontpellier.hai704i.hotel.contrat.v1.*;
import io.grpc.Context;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class AgenceGrpcService extends AgenceServiceGrpc.AgenceServiceImplBase {

    private final AgenceProperties props;
    private final HotelClientPool pool;
    private final Map<String, String> indexHotelsParCle = new ConcurrentHashMap<>();
    private final Map<String, String> indexHotelsParReference = new ConcurrentHashMap<>();

    public AgenceGrpcService(AgenceProperties props, HotelClientPool pool) {
        this.props = props;
        this.pool = pool;
    }

    @Override
    public void rechercherOffres(ChercherOffresRequest req, StreamObserver<EvenementRecherche> obs) {
        if (req.getVille().isBlank()) {
            obs.onError(Status.INVALID_ARGUMENT.withDescription("La ville est obligatoire").asRuntimeException());
            return;
        }
        Sejour.Builder sejour = Sejour.newBuilder()
                .setDateArrivee(req.getDateArrivee())
                .setDateDepart(req.getDateDepart())
                .setPersonnes(Math.max(1, req.getPersonnes()));
        RechercherOffresRequest.Builder hotelReq = RechercherOffresRequest.newBuilder()
                .setVille(req.getVille())
                .setSejour(sejour);
        if (req.hasPrixMaxCentimes()) {
            hotelReq.setPrixMaxCentimes(req.getPrixMaxCentimes());
        }

        for (String nomHotel : pool.nomsHotels()) {
            if (Context.current().isCancelled()) {
                return;
            }
            try {
                RechercherOffresResponse resp = pool.stubPour(nomHotel).rechercherOffres(hotelReq.build());
                for (OffreResume offre : resp.getOffresList()) {
                    if (Context.current().isCancelled()) {
                        return;
                    }
                    String cle = props.code() + "#" + nomHotel + "#" + offre.getIdentifiant();
                    indexHotelsParCle.put(cle, nomHotel);
                    OffreAgence dto = OffreAgence.newBuilder()
                            .setCleOffre(cle)
                            .setCodeAgence(props.code())
                            .setCodeHotel(offre.getCodeHotel())
                            .setIdentifiantOffreHotel(offre.getIdentifiant())
                            .setNomHotel(offre.getNomHotel())
                            .setVille(offre.getVille())
                            .setEtoiles(offre.getEtoiles())
                            .setTypeChambre(offre.getTypeChambre())
                            .setNombreLits(offre.getNombreLits())
                            .setPrixTotalCentimes(offre.getTarifPartenaire().getCentimes())
                            .setDevise(offre.getTarifPartenaire().getDevise())
                            .setPhotoDisponible(offre.getPhotoDisponible())
                            .build();
                    obs.onNext(EvenementRecherche.newBuilder().setOffre(dto).build());
                }
            } catch (StatusRuntimeException e) {
                HotelClientPool.Incident inc = pool.traduireErreur(nomHotel, e);
                obs.onNext(EvenementRecherche.newBuilder()
                        .setIncident(IncidentHotel.newBuilder()
                                .setHotel(inc.hotel())
                                .setCategorie(inc.type().name())
                                .setDetail(inc.detail())
                                .build())
                        .build());
            }
        }
        if (!Context.current().isCancelled()) {
            obs.onCompleted();
        }
    }

    @Override
    public void consulterOffre(ConsulterOffreAgenceRequest req, StreamObserver<ConsulterOffreAgenceResponse> obs) {
        String nomHotel = indexHotelsParCle.get(req.getCleOffre());
        if (nomHotel == null) {
            obs.onError(Status.NOT_FOUND.withDescription("Cle d'offre inconnue : " + req.getCleOffre()).asRuntimeException());
            return;
        }
        String idHotel = extraireIdHotel(req.getCleOffre());
        try {
            ConsulterOffreResponse resp = pool.stubPour(nomHotel)
                    .consulterOffre(ConsulterOffreRequest.newBuilder().setIdentifiant(idHotel).build());
            OffreResume offre = resp.getOffre();
            OffreAgence dto = OffreAgence.newBuilder()
                    .setCleOffre(req.getCleOffre())
                    .setCodeAgence(props.code())
                    .setCodeHotel(offre.getCodeHotel())
                    .setIdentifiantOffreHotel(offre.getIdentifiant())
                    .setNomHotel(offre.getNomHotel())
                    .setVille(offre.getVille())
                    .setEtoiles(offre.getEtoiles())
                    .setTypeChambre(offre.getTypeChambre())
                    .setNombreLits(offre.getNombreLits())
                    .setPrixTotalCentimes(offre.getTarifPartenaire().getCentimes())
                    .setDevise(offre.getTarifPartenaire().getDevise())
                    .setPhotoDisponible(offre.getPhotoDisponible())
                    .build();
            obs.onNext(ConsulterOffreAgenceResponse.newBuilder()
                    .setOffre(dto)
                    .setDescription(resp.getDescription())
                    .setVersion(resp.getVersion())
                    .build());
            obs.onCompleted();
        } catch (StatusRuntimeException e) {
            obs.onError(e.getStatus().withDescription(pool.traduireErreur(nomHotel, e).detail()).asRuntimeException());
        }
    }

    @Override
    public void reserver(ReserverAgenceRequest req, StreamObserver<ReserverAgenceResponse> obs) {
        String nomHotel = indexHotelsParCle.get(req.getCleOffre());
        if (nomHotel == null) {
            obs.onError(Status.NOT_FOUND.withDescription("Cle d'offre inconnue : " + req.getCleOffre()).asRuntimeException());
            return;
        }
        String idHotel = extraireIdHotel(req.getCleOffre());
        try {
            CreerReservationRequest hotelReq = CreerReservationRequest.newBuilder()
                    .setIdRequete(req.getIdRequete())
                    .setIdentifiantOffre(idHotel)
                    .setSejour(Sejour.newBuilder()
                            .setDateArrivee(req.getDateArrivee())
                            .setDateDepart(req.getDateDepart())
                            .setPersonnes(Math.max(1, req.getPersonnes())))
                    .setClientNom(req.getClientNom())
                    .setClientPrenom(req.getClientPrenom())
                    .build();
            CreerReservationResponse resp = pool.stubPour(nomHotel).creerReservation(hotelReq);
            indexHotelsParReference.put(resp.getReference(), nomHotel);
            obs.onNext(ReserverAgenceResponse.newBuilder()
                    .setReference(resp.getReference())
                    .setStatut(resp.getStatut())
                    .setMontantTotalCentimes(resp.getMontantTotal().getCentimes())
                    .setDevise(resp.getMontantTotal().getDevise())
                    .build());
            obs.onCompleted();
        } catch (StatusRuntimeException e) {
            obs.onError(e.getStatus().withDescription(pool.traduireErreur(nomHotel, e).detail()).asRuntimeException());
        }
    }

    @Override
    public void annuler(AnnulerAgenceRequest req, StreamObserver<AnnulerAgenceResponse> obs) {
        if (pool.nomsHotels().isEmpty()) {
            obs.onError(Status.FAILED_PRECONDITION.withDescription("Aucun hotel configure").asRuntimeException());
            return;
        }
        String nomHotel = resoudreHotelPourReference(req.getReference());
        if (nomHotel == null) {
            obs.onError(Status.NOT_FOUND.withDescription("Reference inconnue : " + req.getReference()).asRuntimeException());
            return;
        }
        try {
            AnnulerReservationResponse resp = pool.stubPour(nomHotel)
                    .annulerReservation(AnnulerReservationRequest.newBuilder()
                            .setIdRequete(req.getIdRequete())
                            .setReference(req.getReference())
                            .build());
            obs.onNext(AnnulerAgenceResponse.newBuilder()
                    .setReference(resp.getReference())
                    .setStatut(resp.getStatut())
                    .build());
            obs.onCompleted();
        } catch (StatusRuntimeException e) {
            obs.onError(e.getStatus().withDescription(pool.traduireErreur(nomHotel, e).detail()).asRuntimeException());
        }
    }

    private String extraireIdHotel(String cleOffre) {
        int idx = cleOffre.lastIndexOf('#');
        return idx >= 0 ? cleOffre.substring(idx + 1) : cleOffre;
    }

    private String resoudreHotelPourReference(String reference) {
        String connue = indexHotelsParReference.get(reference);
        if (connue != null) {
            return connue;
        }
        int sep = reference.indexOf(':');
        if (sep > 0) {
            String candidat = reference.substring(0, sep);
            if (pool.nomsHotels().contains(candidat)) {
                return candidat;
            }
        }
        if (reference.startsWith("RES-")) {
            String[] parts = reference.split("-", 3);
            if (parts.length >= 2 && pool.nomsHotels().contains(parts[1])) {
                return parts[1];
            }
        }
        return null;
    }

    @Override
    public void telechargerPhoto(
            TelechargerPhotoAgenceRequest req,
            StreamObserver<MorceauPhotoAgence> obs) {
        if (Context.current().isCancelled()) {
            obs.onError(Status.CANCELLED.withDescription("Flux annule").asRuntimeException());
            return;
        }
        String cle = req.getCleOffre();
        if (cle == null || cle.isBlank()) {
            obs.onError(Status.INVALID_ARGUMENT.withDescription("cle_offre obligatoire").asRuntimeException());
            return;
        }
        String nomHotel = indexHotelsParCle.get(cle);
        if (nomHotel == null) {
            obs.onError(Status.NOT_FOUND.withDescription("Cle d'offre inconnue : " + cle).asRuntimeException());
            return;
        }
        String idHotel = extraireIdHotel(cle);
        pool.telechargerPhoto(nomHotel, idHotel, obs);
    }
}
