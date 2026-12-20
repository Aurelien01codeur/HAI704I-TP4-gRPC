package fr.umontpellier.hai704i.agence;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HotelClientPoolTest {

    @Test
    void traduitDeadlineExceededEnHotelLent() {
        AgenceProperties props = new AgenceProperties("AG1", "secret-ag1-demo", 1500L, List.of(), false, "", "");
        HotelClientPool pool = new HotelClientPool(props);

        HotelClientPool.Incident incident = pool.traduireErreur(
                "H_LENT",
                Status.DEADLINE_EXCEEDED.withDescription("timeout").asRuntimeException()
        );

        assertEquals(HotelClientPool.IncidentType.HOTEL_LENT, incident.type());
        pool.fermer();
    }
}
