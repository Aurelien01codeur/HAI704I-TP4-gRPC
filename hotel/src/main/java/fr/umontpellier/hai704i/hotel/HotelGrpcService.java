package fr.umontpellier.hai704i.hotel;

import com.google.protobuf.ByteString;
import fr.umontpellier.hai704i.hotel.contrat.v1.ConsulterOffreRequest;
import fr.umontpellier.hai704i.hotel.contrat.v1.ConsulterOffreResponse;
import fr.umontpellier.hai704i.hotel.contrat.v1.HotelServiceGrpc;
import fr.umontpellier.hai704i.hotel.contrat.v1.Montant;
import fr.umontpellier.hai704i.hotel.contrat.v1.MorceauPhoto;
import fr.umontpellier.hai704i.hotel.contrat.v1.OffreResume;
import fr.umontpellier.hai704i.hotel.contrat.v1.RechercherOffresRequest;
import fr.umontpellier.hai704i.hotel.contrat.v1.RechercherOffresResponse;
import fr.umontpellier.hai704i.hotel.contrat.v1.TelechargerPhotoRequest;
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
    private final Map<String, OffreResume> offres;

    public HotelGrpcService(HotelProperties props) {
        this.props = props;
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

    @Override
    public void rechercherOffres(
            RechercherOffresRequest request,
            StreamObserver<RechercherOffresResponse> responseObserver) {
        if (request.getVille().isBlank()) {
            responseObserver.onError(Status.INVALID_ARGUMENT
                    .withDescription("La ville est obligatoire")
                    .asRuntimeException());
            return;
        }

        List<OffreResume> resultat = offres.values().stream()
                .filter(o -> o.getVille().equalsIgnoreCase(request.getVille().trim()))
                .filter(o -> !request.hasPrixMaxCentimes()
                        || o.getTarifPartenaire().getCentimes() <= request.getPrixMaxCentimes())
                .toList();

        responseObserver.onNext(RechercherOffresResponse.newBuilder()
                .addAllOffres(resultat)
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void consulterOffre(
            ConsulterOffreRequest request,
            StreamObserver<ConsulterOffreResponse> responseObserver) {
        OffreResume offre = offres.get(request.getIdentifiant());
        if (offre == null) {
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription("Offre introuvable : " + request.getIdentifiant())
                    .asRuntimeException());
            return;
        }

        responseObserver.onNext(ConsulterOffreResponse.newBuilder()
                .setOffre(offre)
                .setDescription("Chambre " + offre.getTypeChambre() + " - " + offre.getNomHotel())
                .setVersion(1L)
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void telechargerPhoto(
            TelechargerPhotoRequest request,
            StreamObserver<MorceauPhoto> responseObserver) {
        if (!offres.containsKey(request.getIdentifiant())) {
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription("Offre introuvable : " + request.getIdentifiant())
                    .asRuntimeException());
            return;
        }

        try (InputStream in = getClass().getResourceAsStream("/photos/chambre-standard.png")) {
            if (in == null) {
                responseObserver.onError(Status.INTERNAL
                        .withDescription("Photo indisponible")
                        .asRuntimeException());
                return;
            }
            byte[] all = in.readAllBytes();
            int chunkSize = 4096;
            int index = 0;
            for (int pos = 0; pos < all.length; pos += chunkSize) {
                int len = Math.min(chunkSize, all.length - pos);
                boolean dernier = (pos + len) >= all.length;
                responseObserver.onNext(MorceauPhoto.newBuilder()
                        .setContenu(ByteString.copyFrom(all, pos, len))
                        .setTypeMedia("image/png")
                        .setIndex(index++)
                        .setDernier(dernier)
                        .build());
            }
            responseObserver.onCompleted();
        } catch (IOException e) {
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Erreur de lecture photo")
                    .asRuntimeException());
        }
    }
}
