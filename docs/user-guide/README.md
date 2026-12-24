# Jakarta Boot 1.4 — Guia do Usuário

O **Jakarta Boot** é uma biblioteca leve e *opinionated* para projetos **Jakarta EE 11** (Java 21+) que elimina configurações XML repetitivas (`persistence.xml`, `web.xml`, `faces-config.xml`, `beans.xml`) e aplica *Security by Default* sem abrir mão dos padrões oficiais da plataforma.

## 1. Starters Disponíveis

Adicione apenas o *starter* adequado ao seu ambiente de execução no `pom.xml`:

| Starter | Ambiente Alvo | O que inclui |
| :--- | :--- | :--- |
| `jakarta-boot-starter-web` | WildFly, Payara, GlassFish, Open Liberty | Core + APIs CDI, JAX-RS, JPA, Data, Security |
| `jakarta-boot-starter-tomcat` | Apache Tomcat 11 | Starter Web + Weld (CDI), Hibernate 7, Narayana (JTA), HikariCP |
| `jakarta-boot-starter-faces` | WildFly, Payara, GlassFish, Open Liberty | Starter Web + Autoconfiguração Zero-XML Jakarta Faces 4.1 |
| `jakarta-boot-starter-faces-tomcat` | Apache Tomcat 11 | Starter Tomcat + Eclipse Mojarra 4.1 + Expressly 6.0 |

```xml
<dependency>
    <groupId>io.github.jakartaboot</groupId>
    <artifactId>jakarta-boot-starter-faces-tomcat</artifactId>
    <version>1.4.0-SNAPSHOT</version>
</dependency>
```

---

## 2. Configuração e Perfis (`application.properties`)

O arquivo `src/main/resources/application.properties` centraliza toda a configuração com suporte a **interpolação de variáveis de ambiente** (`${DB_PASSWORD:senha_local}`) e **perfis** (`application-dev.properties`, `application-prod.properties`):

```properties
jakarta.profiles.active=dev

# Banco de dados principal (driver e dialeto inferidos pela URL)
jakarta.datasource.url=jdbc:postgresql://localhost:5432/appdb
jakarta.datasource.username=app
jakarta.datasource.password=\${DB_PASSWORD:secret}
jakarta.datasource.pool.max-size=20

# JPA & Jakarta Data
jakarta.jpa.ddl-auto=update
jakarta.jpa.show-sql=true
```

### Múltiplos DataSources
Defina prefixos nomeados para conectar a múltiplos bancos simultaneamente:

```properties
jakarta.datasource.analytics.url=jdbc:mysql://localhost:3306/analytics
jakarta.datasource.analytics.username=report
jakarta.datasource.analytics.password=\${ANALYTICS_PASS}
```

Injete pelo qualificador `@Named` ou vincule diretamente a um repositório Jakarta Data:

```java
@Inject
@Named("analytics")
DataSource analyticsDataSource;

@Repository(dataStore = "analytics")
public interface MetricRepository extends CrudRepository<Metric, Long> { }
```

---

## 3. Jakarta Faces 4.1 Zero-XML

Basta criar páginas `.xhtml` em `src/main/webapp` ou `src/main/resources/META-INF/resources`. O `FacesServlet` (`*.xhtml`) é registrado automaticamente e qualquer propriedade `jakarta.faces.<kebab-case>` é traduzida para os `context-param` nativos:

```properties
jakarta.faces.project-stage=Development
jakarta.faces.state-saving-method=server
jakarta.faces.welcome-files=index.xhtml

# Passthrough genérico para bibliotecas de componentes (PrimeFaces, OmniFaces)
jakarta.servlet.context-params.primefaces.THEME=saga
```

---

## 4. Internacionalização (i18n) e UTF-8 Automático

* Todas as requisições e respostas HTTP recebem codificação `UTF-8` automaticamente.
* Crie `src/main/resources/messages.properties`, `messages_pt_BR.properties` e `messages_en.properties` em UTF-8.
* Acesse diretamente nas páginas `.xhtml` via `#{msg['chave']}` (sem `faces-config.xml`) e nas anotações do Bean Validation (`@NotBlank(message = "{usuario.nome.obrigatorio}")`).

```properties
jakarta.i18n.basename=messages
jakarta.i18n.bundle-var=msg
jakarta.i18n.default-locale=pt-BR
jakarta.i18n.supported-locales=pt-BR,en-US
```

---

## 5. REST Problem Details (RFC 9457)

Exceções não tratadas em recursos Jakarta REST são convertidas automaticamente para `application/problem+json` (incluindo erros de validação `@Valid` em HTTP `400` com a lista `errors`):

```properties
jakarta.rest.problem-details.enabled=true
jakarta.rest.problem-details.base-type-uri=https://suaempresa.com
```

---

## 6. Segurança e Hardening (`Security by Default`)

### OAuth2 / OIDC (APIs REST + Views Faces)
```properties
jakarta.security.oauth2.issuer-uri=https://suaempresa.com
jakarta.security.oauth2.client-id=minha-app
# Opcional: habilita login com redirecionamento para views Jakarta Faces
jakarta.security.oauth2.client-secret=\${OIDC_SECRET}
jakarta.security.oauth2.redirect-uri=https://suaempresa.com
```

### Guardrails Automáticos em Produção (`jakarta.profiles.active=prod`)
Quando o perfil `prod` está ativo, o Jakarta Boot aplica travas *Fail-Fast* na inicialização:
1. **Fail-Closed:** Impede o boot se houver beans com `@RolesAllowed` ou `@DeclareRoles` sem `jakarta.security.oauth2.issuer-uri` configurado.
2. **Proteção de Schema:** Bloqueia `jakarta.jpa.ddl-auto` destrutivo (`create`, `create-drop`, `drop`).
3. **Hardening Faces:** Bloqueia `project-stage=Development`, exige `jakarta.faces.state-encryption-key` se `state-saving-method=client`, ativa `FACELETS_SKIP_COMMENTS=true` e bloqueia downloads de `.class`, `.properties`, `.yaml` e `.xml` via `RESOURCE_EXCLUDES`.
4. **Cabeçalhos HTTP Defensivos:** Injeta `X-Content-Type-Options: nosniff`, `X-Frame-Options: SAMEORIGIN`, `Referrer-Policy` e `Strict-Transport-Security` (em HTTPS).
5. **Health Checks (`/health/live` e `/health/ready`):** Cacheia consultas ao banco por `5s` (`jakarta.health.cache-ttl`) e restringe acesso externo a redes privadas/localhost ou às roles definidas em `jakarta.health.security.roles`.

---

## 7. Live Reload em Desenvolvimento

Execute com o plugin Maven para monitorar alterações em `.class`, `.properties`, `.xhtml`, `.css` e `.js`:

```bash
mvn package jakarta-boot:run -Dserver=tomcat
```
