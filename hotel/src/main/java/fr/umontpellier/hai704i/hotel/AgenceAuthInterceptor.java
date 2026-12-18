package fr.umontpellier.hai704i.hotel;

import io.grpc.*;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AgenceAuthInterceptor implements ServerInterceptor {

    public static final Context.Key<HotelProperties.PartenaireConfig> PARTENAIRE_CTX =
            Context.key("partenaire-agence");

    private static final Metadata.Key<String> AGENCE_ID_KEY =
            Metadata.Key.of("x-agence-id", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> AGENCE_SECRET_KEY =
            Metadata.Key.of("x-agence-secret", Metadata.ASCII_STRING_MARSHALLER);

    private final HotelProperties props;

    public AgenceAuthInterceptor(HotelProperties props) {
        this.props = props;
    }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {

        String serviceName = call.getMethodDescriptor().getServiceName();
        if (!"hai704i.hotel.v1.HotelService".equals(serviceName)) {
            return next.startCall(call, headers);
        }

        String code = headers.get(AGENCE_ID_KEY);
        String secret = headers.get(AGENCE_SECRET_KEY);
        if (code == null || code.isBlank() || secret == null || secret.isBlank()) {
            call.close(Status.UNAUTHENTICATED.withDescription("Identite ou secret d'agence manquant"), new Metadata());
            return new ServerCall.Listener<>() {};
        }

        List<HotelProperties.PartenaireConfig> partenaires =
                props.partenaires() == null ? List.of() : props.partenaires();

        HotelProperties.PartenaireConfig partenaire = partenaires.stream()
                .filter(p -> p.code().equals(code) && p.secret().equals(secret))
                .findFirst()
                .orElse(null);

        if (partenaire == null) {
            call.close(Status.UNAUTHENTICATED.withDescription("Agence inconnue ou secret invalide"), new Metadata());
            return new ServerCall.Listener<>() {};
        }

        Context ctx = Context.current().withValue(PARTENAIRE_CTX, partenaire);
        return Contexts.interceptCall(ctx, call, headers, next);
    }
}
