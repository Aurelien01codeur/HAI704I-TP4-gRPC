package fr.umontpellier.hai704i.agence;

import fr.umontpellier.hai704i.hotel.contrat.v1.*;
import io.grpc.StatusRuntimeException;
import org.springframework.stereotype.Service;

@Service
public class AgenceReservationService {

    private final HotelClientPool pool;

    public AgenceReservationService(HotelClientPool pool) {
        this.pool = pool;
    }

    public CreerReservationResponse reserver(String nomHotel, CreerReservationRequest req) {
        return pool.stubPour(nomHotel).creerReservation(req);
    }

    public AnnulerReservationResponse annuler(String nomHotel, AnnulerReservationRequest req) {
        return pool.stubPour(nomHotel).annulerReservation(req);
    }

    public HotelClientPool.Incident incident(String nomHotel, StatusRuntimeException e) {
        return pool.traduireErreur(nomHotel, e);
    }
}
