package io.github.jakartaboot.core;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.core.concurrency.VirtualThreadExecutorProvider;
import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.health.HealthCheckEvaluator;
import io.github.jakartaboot.core.health.HealthCheckServlet;
import io.github.jakartaboot.core.jdbc.DataSourceRegistry;
import io.github.jakartaboot.core.jpa.PersistenceUnitManager;
import io.github.jakartaboot.core.security.JwtTokenValidator;
import io.github.jakartaboot.core.security.OAuth2JwtAuthenticationMechanism;
import jakarta.security.enterprise.AuthenticationStatus;
import jakarta.security.enterprise.authentication.mechanism.http.HttpMessageContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CloudNativeAndSecurityTest {

    @Test
    void deveCriarVirtualThreadsQuandoHabilitado() throws Exception {
        Properties props = new Properties();
        props.setProperty("jakarta.threads.virtual.enabled", "true");

        try (VirtualThreadExecutorProvider provider = new VirtualThreadExecutorProvider(createConfig(props))) {
            assertThat(provider.isVirtualThreadsEnabled()).isTrue();
            Boolean isVirtual = provider.getExecutorService().submit(() -> Thread.currentThread().isVirtual()).get();
            assertThat(isVirtual).isTrue();
        }
    }

        @Test
    void deveAvaliarHealthChecksLiveEReady() throws Exception {
        DataSourceConfig cfg = new DataSourceConfig(
                "default", "java:app/jdbc/default", "jdbc:h2:mem:db",
                "sa", "", "org.h2.Driver", "org.hibernate.dialect.H2Dialect",
                1, 5, 60_000L, 5_000L
        );

        DataSource mockDs = mock(DataSource.class);
        Connection mockConn = mock(Connection.class);
        when(mockDs.getConnection()).thenReturn(mockConn);
        when(mockConn.isValid(2)).thenReturn(true);

        DataSourceRegistry registry = mock(DataSourceRegistry.class);
        when(registry.getAllConfigs()).thenReturn(List.of(cfg));
        when(registry.getDataSource("default")).thenReturn(mockDs);

        HealthCheckEvaluator evaluator = new HealthCheckEvaluator(registry);
        assertThat(evaluator.checkLiveness().up()).isTrue();

        var readiness = evaluator.checkReadiness();
        assertThat(readiness.up()).isTrue();
        assertThat(readiness.toJson()).contains("\"datasource.default\":\"UP\"");

        // Testa Servlet HTTP GET /health/ready
        HealthCheckServlet servlet = new HealthCheckServlet();
        var field = HealthCheckServlet.class.getDeclaredField("evaluator");
        field.setAccessible(true);
        field.set(servlet, evaluator);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        StringWriter body = new StringWriter();
        when(req.getMethod()).thenReturn("GET"); // <--- ADICIONE ESTA LINHA AQUI
        when(req.getServletPath()).thenReturn("/health/ready");
        when(resp.getWriter()).thenReturn(new PrintWriter(body));

        servlet.service(req, resp);
        verify(resp).setStatus(HttpServletResponse.SC_OK);
        assertThat(body.toString()).contains("\"status\":\"UP\"");
    }

    @Test
    void deveValidarTokenJwtEAutenticarRequisicao() {
        String issuer = "https://exemplo.com";
        String clientId = "minha-app";
        long futureExp = Instant.now().plusSeconds(3600).getEpochSecond();

        String payload = """
                {"iss":"%s","aud":"%s","sub":"joao.silva","exp":%d,"roles":["USER","ADMIN"]}
                """.formatted(issuer, clientId, futureExp);
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String fakeJwt = "eyJhbGciOiJSUzI1NiJ9." + encodedPayload + ".signature";

        Properties props = new Properties();
        props.setProperty("jakarta.security.oauth2.issuer-uri", issuer);
        props.setProperty("jakarta.security.oauth2.client-id", clientId);

        OAuth2JwtAuthenticationMechanism mechanism = new OAuth2JwtAuthenticationMechanism(createConfig(props));

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        HttpMessageContext ctx = mock(HttpMessageContext.class);

        when(req.getHeader("Authorization")).thenReturn("Bearer " + fakeJwt);
        when(ctx.notifyContainerAboutLogin("joao.silva", Set.of("USER", "ADMIN")))
                .thenReturn(AuthenticationStatus.SUCCESS);

        AuthenticationStatus status = mechanism.validateRequest(req, resp, ctx);
        assertThat(status).isEqualTo(AuthenticationStatus.SUCCESS);

        // Testa token expirado
        JwtTokenValidator validator = new JwtTokenValidator(issuer, clientId);
        String expiredPayload = """
                {"iss":"%s","aud":"%s","sub":"joao","exp":1000}
                """.formatted(issuer, clientId);
        String expiredJwt = "header." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(expiredPayload.getBytes(StandardCharsets.UTF_8)) + ".sig";
        assertThat(validator.validate(expiredJwt)).isEmpty();
    }

    private BootConfiguration createConfig(Properties props) {
        try {
            var constructor = BootConfiguration.class.getDeclaredConstructor(Properties.class, Map.class, ClassLoader.class);
            constructor.setAccessible(true);
            return constructor.newInstance(props, Map.of(), null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

        @Test
    void devePermitirInstanciacaoDeConstrutoresProxyCdi() {
        Object h = new HealthCheckEvaluator();
        Object d = new DataSourceRegistry();
        Object p = new PersistenceUnitManager();
        Object v = new VirtualThreadExecutorProvider();

        assertThat(h).isNotNull();
        assertThat(d).isNotNull();
        assertThat(p).isNotNull();
        assertThat(v).isNotNull();
    }


}
