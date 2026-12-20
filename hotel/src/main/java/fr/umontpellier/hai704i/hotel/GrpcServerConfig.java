package fr.umontpellier.hai704i.hotel;

import io.grpc.ServerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.server.ServerBuilderCustomizer;

@Configuration
public class GrpcServerConfig {

    @Bean
    <T extends ServerBuilder<T>> ServerBuilderCustomizer<T> hotelInterceptors(
            CorrelationLogInterceptor correlationLogInterceptor,
            AgenceAuthInterceptor agenceAuthInterceptor) {
        return serverBuilder -> serverBuilder
                .intercept(correlationLogInterceptor)
                .intercept(agenceAuthInterceptor);
    }
}
