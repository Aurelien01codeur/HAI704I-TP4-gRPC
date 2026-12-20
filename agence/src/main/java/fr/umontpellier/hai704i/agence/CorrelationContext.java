package fr.umontpellier.hai704i.agence;

import io.grpc.*;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

public final class CorrelationContext {
    public static final Metadata.Key<String> HEADER_KEY =
            Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER);
    public static final Context.Key<String> CONTEXT_KEY =
            Context.key("x-correlation-id");

    private CorrelationContext() {}

    public static String currentOrGenerate() {
        String existing = CONTEXT_KEY.get();
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        return UUID.randomUUID().toString().substring(0, 8);
    }

    @Component
    public static class ServerInterceptor implements io.grpc.ServerInterceptor {
        private static final Logger log = LoggerFactory.getLogger(ServerInterceptor.class);

        @Override
        public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
                ServerCall<ReqT, RespT> call,
                Metadata headers,
                ServerCallHandler<ReqT, RespT> next) {
            String corrId = headers.get(HEADER_KEY);
            if (corrId == null || corrId.isBlank()) {
                corrId = UUID.randomUUID().toString().substring(0, 8);
            }
            Deadline deadline = Context.current().getDeadline();
            long remainingMs = deadline != null ? deadline.timeRemaining(TimeUnit.MILLISECONDS) : -1L;
            log.info("[agence] corrId={} method={} deadlineRemainingMs={}",
                    corrId, call.getMethodDescriptor().getFullMethodName(), remainingMs);
            Context ctx = Context.current().withValue(CONTEXT_KEY, corrId);
            return Contexts.interceptCall(ctx, call, headers, next);
        }
    }
}
