package io.github.jakartaboot.core.rest;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProblemDetailsExceptionMapperTest {

    @org.junit.jupiter.api.BeforeAll
    static void initStubRuntimeDelegate() {
        jakarta.ws.rs.ext.RuntimeDelegate.setInstance(new jakarta.ws.rs.ext.RuntimeDelegate() {
            @Override
            public jakarta.ws.rs.core.EntityPart.Builder createEntityPartBuilder(String partName) {
                throw new UnsupportedOperationException();
            }

            @Override
            public jakarta.ws.rs.core.UriBuilder createUriBuilder() {
                throw new UnsupportedOperationException();
            }

            @Override
            public jakarta.ws.rs.core.Response.ResponseBuilder createResponseBuilder() {
                return new StubResponseBuilder();
            }

            @Override
            public jakarta.ws.rs.core.Variant.VariantListBuilder createVariantListBuilder() {
                throw new UnsupportedOperationException();
            }

            @Override
            public <T> T createEndpoint(jakarta.ws.rs.core.Application application, Class<T> endpointType) {
                throw new UnsupportedOperationException();
            }

            @Override
            @SuppressWarnings("unchecked")
            public <T> HeaderDelegate<T> createHeaderDelegate(Class<T> type) {
                return new HeaderDelegate<>() {
                    @Override
                    public T fromString(String value) {
                        String[] parts = value.split("/", 2);
                        return (T) new jakarta.ws.rs.core.MediaType(
                                parts[0],
                                parts.length > 1 ? parts[1] : "*");
                    }

                    @Override
                    public String toString(T value) {
                        if (value instanceof jakarta.ws.rs.core.MediaType mt) {
                            return mt.getType() + "/" + mt.getSubtype();
                        }
                        return String.valueOf(value);
                    }

                };
            }

            @Override
            public jakarta.ws.rs.core.Link.Builder createLinkBuilder() {
                throw new UnsupportedOperationException();
            }

            @Override
            public java.util.concurrent.CompletionStage<jakarta.ws.rs.SeBootstrap.Instance> bootstrap(
                    jakarta.ws.rs.core.Application application,
                    jakarta.ws.rs.SeBootstrap.Configuration configuration) {
                throw new UnsupportedOperationException();
            }

            @Override
            public java.util.concurrent.CompletionStage<jakarta.ws.rs.SeBootstrap.Instance> bootstrap(
                    Class<? extends jakarta.ws.rs.core.Application> clazz,
                    jakarta.ws.rs.SeBootstrap.Configuration configuration) {
                throw new UnsupportedOperationException();
            }

            @Override
            public jakarta.ws.rs.SeBootstrap.Configuration.Builder createConfigurationBuilder() {
                throw new UnsupportedOperationException();
            }
        });
    }

    private static final class StubResponseBuilder extends jakarta.ws.rs.core.Response.ResponseBuilder {
        private int status = 200;
        private Object entity;
        private jakarta.ws.rs.core.MediaType mediaType;

        @Override
        public Response build() {
            return new Response() {
                @Override
                public int getStatus() {
                    return status;
                }

                @Override
                public StatusType getStatusInfo() {
                    return Status.fromStatusCode(status);
                }

                @Override
                public Object getEntity() {
                    return entity;
                }

                @Override
                public <T> T readEntity(Class<T> entityType) {
                    return entityType.cast(entity);
                }

                @Override
                public <T> T readEntity(jakarta.ws.rs.core.GenericType<T> entityType) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public <T> T readEntity(Class<T> entityType, java.lang.annotation.Annotation[] annotations) {
                    return entityType.cast(entity);
                }

                @Override
                public <T> T readEntity(jakarta.ws.rs.core.GenericType<T> entityType,
                        java.lang.annotation.Annotation[] annotations) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public boolean hasEntity() {
                    return entity != null;
                }

                @Override
                public boolean bufferEntity() {
                    return true;
                }

                @Override
                public void close() {
                }

                @Override
                public jakarta.ws.rs.core.MediaType getMediaType() {
                    return mediaType;
                }

                @Override
                public java.util.Locale getLanguage() {
                    return null;
                }

                @Override
                public int getLength() {
                    return -1;
                }

                @Override
                public java.util.Set<String> getAllowedMethods() {
                    return java.util.Set.of();
                }

                @Override
                public java.util.Map<String, jakarta.ws.rs.core.NewCookie> getCookies() {
                    return java.util.Map.of();
                }

                @Override
                public jakarta.ws.rs.core.EntityTag getEntityTag() {
                    return null;
                }

                @Override
                public java.util.Date getDate() {
                    return null;
                }

                @Override
                public java.util.Date getLastModified() {
                    return null;
                }

                @Override
                public java.net.URI getLocation() {
                    return null;
                }

                @Override
                public java.util.Set<jakarta.ws.rs.core.Link> getLinks() {
                    return java.util.Set.of();
                }

                @Override
                public boolean hasLink(String relation) {
                    return false;
                }

                @Override
                public jakarta.ws.rs.core.Link getLink(String relation) {
                    return null;
                }

                @Override
                public jakarta.ws.rs.core.Link.Builder getLinkBuilder(String relation) {
                    return null;
                }

                @Override
                public jakarta.ws.rs.core.MultivaluedMap<String, Object> getMetadata() {
                    return new jakarta.ws.rs.core.MultivaluedHashMap<>();
                }

                @Override
                public jakarta.ws.rs.core.MultivaluedMap<String, String> getStringHeaders() {
                    return new jakarta.ws.rs.core.MultivaluedHashMap<>();
                }

                @Override
                public String getHeaderString(String name) {
                    return null;
                }
            };
        }

        @Override
        public Response.ResponseBuilder clone() {
            return this;
        }

        @Override
        public Response.ResponseBuilder status(int status) {
            this.status = status;
            return this;
        }

        @Override
        public Response.ResponseBuilder status(int status, String reasonPhrase) {
            this.status = status;
            return this;
        }

        @Override
        public Response.ResponseBuilder entity(Object entity) {
            this.entity = entity;
            return this;
        }

        @Override
        public Response.ResponseBuilder entity(Object entity, java.lang.annotation.Annotation[] annotations) {
            this.entity = entity;
            return this;
        }

        @Override
        public Response.ResponseBuilder allow(String... methods) {
            return this;
        }

        @Override
        public Response.ResponseBuilder allow(java.util.Set<String> methods) {
            return this;
        }

        @Override
        public Response.ResponseBuilder cacheControl(jakarta.ws.rs.core.CacheControl cacheControl) {
            return this;
        }

        @Override
        public Response.ResponseBuilder encoding(String encoding) {
            return this;
        }

        @Override
        public Response.ResponseBuilder header(String name, Object value) {
            return this;
        }

        @Override
        public Response.ResponseBuilder replaceAll(jakarta.ws.rs.core.MultivaluedMap<String, Object> headers) {
            return this;
        }

        @Override
        public Response.ResponseBuilder language(String language) {
            return this;
        }

        @Override
        public Response.ResponseBuilder language(java.util.Locale language) {
            return this;
        }

        @Override
        public Response.ResponseBuilder type(jakarta.ws.rs.core.MediaType type) {
            this.mediaType = type;
            return this;
        }

        @Override
        public Response.ResponseBuilder type(String type) {
            this.mediaType = jakarta.ws.rs.core.MediaType.valueOf(type);
            return this;
        }

        @Override
        public Response.ResponseBuilder variant(jakarta.ws.rs.core.Variant variant) {
            return this;
        }

        @Override
        public Response.ResponseBuilder contentLocation(java.net.URI location) {
            return this;
        }

        @Override
        public Response.ResponseBuilder cookie(jakarta.ws.rs.core.NewCookie... cookies) {
            return this;
        }

        @Override
        public Response.ResponseBuilder expires(java.util.Date expires) {
            return this;
        }

        @Override
        public Response.ResponseBuilder lastModified(java.util.Date lastModified) {
            return this;
        }

        @Override
        public Response.ResponseBuilder location(java.net.URI location) {
            return this;
        }

        @Override
        public Response.ResponseBuilder tag(jakarta.ws.rs.core.EntityTag tag) {
            return this;
        }

        @Override
        public Response.ResponseBuilder tag(String tag) {
            return this;
        }

        @Override
        public Response.ResponseBuilder variants(jakarta.ws.rs.core.Variant... variants) {
            return this;
        }

        @Override
        public Response.ResponseBuilder variants(java.util.List<jakarta.ws.rs.core.Variant> variants) {
            return this;
        }

        @Override
        public Response.ResponseBuilder links(jakarta.ws.rs.core.Link... links) {
            return this;
        }

        @Override
        public Response.ResponseBuilder link(java.net.URI uri, String rel) {
            return this;
        }

        @Override
        public Response.ResponseBuilder link(String uri, String rel) {
            return this;
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldMapConstraintViolationExceptionToHttp400WithFieldErrors() {
        Properties props = new Properties();
        props.setProperty("jakarta.rest.problem-details.base-type-uri", "https://example.com");
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);

        ProblemDetailsExceptionMapper mapper = new ProblemDetailsExceptionMapper(config);
        UriInfo uriInfo = mock(UriInfo.class);
        when(uriInfo.getRequestUri()).thenReturn(URI.create("http://localhost:8080/api/users"));
        mapper.uriInfo = uriInfo;

        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        Path.Node node = mock(Path.Node.class);
        when(node.getName()).thenReturn("email");
        when(path.iterator()).thenReturn(List.of(node).iterator());
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn("must be a well-formed email address");

        Response response = mapper.toResponse(new ConstraintViolationException(Set.of(violation)));

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getMediaType().toString()).isEqualTo("application/problem+json");
        String body = response.getEntity().toString();
                assertThat(body)
                .contains("\"type\":\"https://example.com/validation-error\"")
                .contains("\"status\":400")
                .contains("\"instance\":\"/api/users\"")
                .contains("\"field\":\"email\"")
                .contains("must be a well-formed email address");

    }

    @Test
    void shouldHideInternalExceptionDetailsInProductionProfile() {
        Properties prodProps = new Properties();
        prodProps.setProperty("jakarta.profiles.active", "prod");
        BootConfiguration prodConfig = BootConfigurationTestHelper.fromProperties(prodProps);

        ProblemDetailsExceptionMapper prodMapper = new ProblemDetailsExceptionMapper(prodConfig);
        Response prodResponse = prodMapper
                .toResponse(new IllegalStateException("SQL syntax error near table secret_users"));

        assertThat(prodResponse.getStatus()).isEqualTo(500);
        assertThat(prodResponse.getEntity().toString())
                .doesNotContain("secret_users")
                .contains("An unexpected internal error occurred.");

        // Em dev, deve expor o detalhe
        Properties devProps = new Properties();
        devProps.setProperty("jakarta.profiles.active", "dev");
        ProblemDetailsExceptionMapper devMapper = new ProblemDetailsExceptionMapper(
                BootConfigurationTestHelper.fromProperties(devProps));
        Response devResponse = devMapper.toResponse(new IllegalStateException("Detailed debug info\nline2"));
        assertThat(devResponse.getEntity().toString()).contains("Detailed debug info\\nline2");
    }

    @Test
    void shouldMapWebApplicationExceptionAndRespectDisabledFlag() {
        BootConfiguration defaultConfig = BootConfigurationTestHelper.fromProperties(new Properties());
        ProblemDetailsExceptionMapper mapper = new ProblemDetailsExceptionMapper(defaultConfig);

        Response notFound = mapper.toResponse(new NotFoundException("Customer 42 not found"));
        assertThat(notFound.getStatus()).isEqualTo(404);
        assertThat(notFound.getEntity().toString()).contains("\"title\":\"Not Found\"");

        // Quando desabilitado
        Properties disabledProps = new Properties();
        disabledProps.setProperty("jakarta.rest.problem-details.enabled", "false");
        ProblemDetailsExceptionMapper disabledMapper = new ProblemDetailsExceptionMapper(
                BootConfigurationTestHelper.fromProperties(disabledProps));
        Response raw500 = disabledMapper.toResponse(new RuntimeException("boom"));
        assertThat(raw500.getStatus()).isEqualTo(500);
        assertThat(raw500.getEntity()).isNull();
    }
}
