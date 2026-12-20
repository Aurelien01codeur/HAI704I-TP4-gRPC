package fr.umontpellier.hai704i.agence;

import io.grpc.Context;
import io.grpc.Status;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class AgenceResilienceTest {

    @Test
    void traductionErreursUnavailableEtDeadlineExceeded() {
        AgenceProperties props = new AgenceProperties(
                "AG1",
                "secret-ag1-demo",
                200L,
                List.of(),
                false,
                "x-agence-token",
                ""
        );
        HotelClientPool pool = new HotelClientPool(props);

        var incUnavailable = pool.traduireErreur(
                "H_ARRETE",
                Status.UNAVAILABLE.withDescription("connexion refusee").asRuntimeException()
        );
        var incDeadline = pool.traduireErreur(
                "H_LENT",
                Status.DEADLINE_EXCEEDED.withDescription("delai depasse").asRuntimeException()
        );

        assertEquals(HotelClientPool.IncidentType.HOTEL_ARRETE, incUnavailable.type());
        assertTrue(incUnavailable.detail().contains("injoignable"));
        assertEquals(HotelClientPool.IncidentType.HOTEL_LENT, incDeadline.type());
        assertTrue(incDeadline.detail().contains("Deadline depassee"));
    }

    @Test
    void contexteGrpcDetecteAnnulation() {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        Context.CancellableContext ctx = Context.current().withCancellation();
        ctx.run(() -> {
            ctx.cancel(new RuntimeException("client coupe le flux"));
            cancelled.set(Context.current().isCancelled());
        });
        assertTrue(cancelled.get());
    }
}
