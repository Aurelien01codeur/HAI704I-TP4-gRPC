package fr.umontpellier.hai704i.hotel;

import io.grpc.*;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class CorrelationLogInterceptor implements ServerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(CorrelationLogInterceptor.class);
    private static final Metadata.Key<String> CORRELATION_ID =
            Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER);

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {
        String corrId = headers.get(CORRELATION_ID);
        Deadline deadline = Context.current().getDeadline();
        long remainingMs = deadline != null ? deadline.timeRemaining(TimeUnit.MILLISECONDS) : -1L;
        if (corrId != null && !corrId.isBlank()) {
            log.info("[hotel] corrId={} method={} deadlineRemainingMs={}",
                    corrId, call.getMethodDescriptor().getFullMethodName(), remainingMs);
        }
        return next.startCall(call, headers);
    }
}
