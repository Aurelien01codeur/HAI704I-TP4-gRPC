package fr.umontpellier.hai704i.agence;

import io.grpc.ServerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.server.ServerBuilderCustomizer;

@Configuration
public class GrpcServerConfig {

    @Bean
    <T extends ServerBuilder<T>> ServerBuilderCustomizer<T> agenceInterceptors(
            CorrelationContext.ServerInterceptor correlationInterceptor) {
        return serverBuilder -> serverBuilder.intercept(correlationInterceptor);
    }
}
