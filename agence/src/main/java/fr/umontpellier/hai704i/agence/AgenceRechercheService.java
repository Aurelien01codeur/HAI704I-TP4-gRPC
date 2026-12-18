package fr.umontpellier.hai704i.agence;

import fr.umontpellier.hai704i.hotel.contrat.v1.*;
import io.grpc.StatusRuntimeException;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class AgenceRechercheService {

    public record ResultatRecherche(List<OffreResume> offres, List<HotelClientPool.Incident> incidents) {}

    private final HotelClientPool pool;

    public AgenceRechercheService(HotelClientPool pool) {
        this.pool = pool;
    }

    public ResultatRecherche rechercher(RechercherOffresRequest requete) {
        List<OffreResume> offres = new ArrayList<>();
        List<HotelClientPool.Incident> incidents = new ArrayList<>();
        for (String nomHotel : pool.nomsHotels()) {
            try {
                RechercherOffresResponse resp = pool.stubPour(nomHotel).rechercherOffres(requete);
                offres.addAll(resp.getOffresList());
            } catch (StatusRuntimeException e) {
                incidents.add(pool.traduireErreur(nomHotel, e));
            }
        }
        return new ResultatRecherche(offres, incidents);
    }
}
