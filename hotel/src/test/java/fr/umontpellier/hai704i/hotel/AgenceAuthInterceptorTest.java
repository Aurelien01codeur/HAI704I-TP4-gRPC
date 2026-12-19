package fr.umontpellier.hai704i.hotel;

import io.grpc.*;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AgenceAuthInterceptorTest {

    @Test
    void rejetteIdentiteManquanteAvecUnauthenticated() {
        HotelProperties props = new HotelProperties(
                "H1", "Hotel Test", "Montpellier", 4, 12000, "EUR",
                List.of(new HotelProperties.PartenaireConfig("AG1", "secret-ag1-demo", 90, true))
        );
        AgenceAuthInterceptor interceptor = new AgenceAuthInterceptor(props);

        MethodDescriptor.Marshaller<String> marshaller = new MethodDescriptor.Marshaller<>() {
            @Override
            public InputStream stream(String value) {
                return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
            }

            @Override
            public String parse(InputStream stream) {
                return "";
            }
        };

        MethodDescriptor<String, String> method = MethodDescriptor.<String, String>newBuilder()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName("hai704i.hotel.v1.HotelService/RechercherOffres")
                .setRequestMarshaller(marshaller)
                .setResponseMarshaller(marshaller)
                .build();

        final Status[] closedStatus = new Status[1];
        ServerCall<String, String> call = new ForwardingServerCall.SimpleForwardingServerCall<>(null) {
            @Override
            protected ServerCall<String, String> delegate() {
                return new ServerCall<>() {
                    @Override public void request(int numMessages) {}
                    @Override public void sendHeaders(Metadata headers) {}
                    @Override public void sendMessage(String message) {}
                    @Override public void close(Status status, Metadata trailers) { closedStatus[0] = status; }
                    @Override public boolean isCancelled() { return false; }
                    @Override public MethodDescriptor<String, String> getMethodDescriptor() { return method; }
                };
            }
        };

        interceptor.interceptCall(call, new Metadata(), (c, h) -> new ServerCall.Listener<>() {});
        assertEquals(Status.Code.UNAUTHENTICATED, closedStatus[0].getCode());
    }
}
