package in.pandac.ecommerce.config;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class FeignCorrelationInterceptor implements RequestInterceptor {

    private final String internalToken;

    public FeignCorrelationInterceptor() {
        this("");
    }

    @Autowired
    public FeignCorrelationInterceptor(
            @Value("${app.security.internal-token:}") String internalToken
    ) {
        this.internalToken = internalToken != null ? internalToken.trim() : "";
    }

    @Override
    public void apply(RequestTemplate template) {
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId != null && !correlationId.isBlank()) {
            template.header(CorrelationIdFilter.HEADER, correlationId);
        }
        if (!internalToken.isEmpty()) {
            template.header(InternalServiceAuthFilter.HEADER, internalToken);
        }
    }
}
