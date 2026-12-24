# Jakarta Boot

[![Java 21+](https://shields.io)](https://openjdk.org)
[![Jakarta EE 11](https://shields.io)](https://jakarta.ee)
[![Version](https://shields.io)](https://github.com)
[![License](https://shields.io)](https://opensource.org)
[![Initializr](https://shields.io)](https://<seu-usuario>.github.io/jakarta-boot/)

**Write Once, Configure Once.**  
O **Jakarta Boot** é uma biblioteca Java leve, performática e *opinionated* projetada para eliminar o *boilerplate* XML/CLI (`persistence.xml`, `web.xml`, `faces-config.xml`, `beans.xml`) na configuração de servidores de aplicação (**WildFly, Payara, GlassFish, Open Liberty**) e contêineres servlet (**Apache Tomcat 11+**) em projetos **Jakarta EE 11**, aplicando **Security by Default** desde o primeiro deploy.

---

## Principais Recursos

* **Configuração Unificada & Segura:** Um único `application.properties` (com suporte a perfis `application-{profile}.properties`, interpolação `${VAR:default}`, *System Properties* e mascaramento automático de segredos em logs).
* **Zero-Config DataSource & Multi-DataSource:** Inferência automática de driver JDBC e dialeto SQL a partir da URL, ajuste agnóstico de pool de conexões e suporte nativo a múltiplos bancos (`@Inject @Named("auditoria")`).
* **Jakarta Data 1.0 & JPA 3.2 sem `persistence.xml`:** Registro programático da `PersistenceUnit` e injeção direta de interfaces `@Repository` com transações JTA (`@Transactional`).
* **Migrations Nativas (Flyway & Liquibase):** Execução automática de scripts SQL ou changelogs YAML/XML antes da inicialização do JPA.
* **Jakarta Faces 4.1 Zero-XML:** Registro automático do `FacesServlet` (`*.xhtml`), tradução de propriedades `jakarta.faces.*`, passthrough de `ServletContext` (`jakarta.servlet.context-params.*`) e starters dedicados para EE completo ou Tomcat 11.
* **Internacionalização (i18n) & UTF-8 Automático:** Codificação `UTF-8` forçada em requisições/respostas HTTP, exposição automática de `#{msg['chave']}` nas views Faces e interpolação unificada no Jakarta Bean Validation (`{chave}`).
* **REST Problem Details (RFC 9457):** Padronização global de erros HTTP em `application/problem+json`, incluindo erros de validação `@Valid` (`400 Bad Request`) e ocultação automática de detalhes internos em produção.
* **Security by Default & Cloud-Native:** Cabeçalhos de segurança HTTP padrão (`nosniff`, `X-Frame-Options`, `Referrer-Policy`, `HSTS`), OAuth2/OIDC (Bearer JWT + fluxo de redirecionamento para Faces), travas *Fail-Fast* em produção e endpoints `/health/live` e `/health/ready` protegidos com cache TTL.

---

## 🌐 Quickstart Web (Initializr)

Gere a estrutura completa do seu projeto **Jakarta Boot** direto pelo navegador (com `pom.xml`, `application.properties`, `.gitignore`, migrations e código inicial prontos para download):

👉 **[Abrir Jakarta Boot Initializr](https://<seu-usuario>.github.io/jakarta-boot/)**

### Presets Prontos (1 Clique)

| Arquitetura | Servidor | Stack Incluída | Link Direto |
| :--- | :--- | :--- | :--- |
| **Web UI Moderna (Recomendado)** | Apache Tomcat 11+ | Jakarta Faces 4.1 + Flyway + H2 + Virtual Threads | [Gerar Projeto →](https://<seu-usuario>.github.io/jakarta-boot/?server=tomcat&java=21&vthreads=1&deps=faces,flyway,h2) |
| **Web UI Corporativa** | Apache Tomcat 11+ | Jakarta Faces 4.1 + PrimeFaces 14 + PostgreSQL + Flyway | [Gerar Projeto →](https://<seu-usuario>.github.io/jakarta-boot/?server=tomcat&java=21&vthreads=1&deps=faces,primefaces,postgresql,flyway) |
| **API REST + Segurança** | Apache Tomcat 11+ | JAX-RS + PostgreSQL + Flyway + OAuth2/OIDC | [Gerar Projeto →](https://<seu-usuario>.github.io/jakarta-boot/?server=tomcat&java=21&vthreads=1&deps=postgresql,flyway,oidc) |
| **Enterprise Full Stack** | WildFly / Payara / Liberty | Jakarta Faces 4.1 + PostgreSQL + Liquibase + Multi-DataSource | [Gerar Projeto →](https://<seu-usuario>.github.io/jakarta-boot/?server=wildfly&java=21&vthreads=1&multids=1&deps=faces,postgresql,liquibase) |

---

## Quickstart Manual (5 Minutos)

### 1. Adicione a dependência no `pom.xml`

Escolha o *starter* adequado ao seu ambiente de execução:

**Para APIs REST / Jakarta EE 11 completo (WildFly, Payara, GlassFish, Open Liberty):**
```xml
<dependency>
    <groupId>io.github.jakartaboot</groupId>
    <artifactId>jakarta-boot-starter-web</artifactId>
    <version>1.4.0-SNAPSHOT</version>
</dependency>

```

**Para APIs REST no Apache Tomcat 11+ (embarca Weld CDI, Hibernate 7, Narayana JTA e HikariCP):**
```xml
<dependency>
    <groupId>io.github.jakartaboot</groupId>
    <artifactId>jakarta-boot-starter-tomcat</artifactId>
    <version>1.4.0-SNAPSHOT</version>
</dependency>
```

**Para Aplicações Web com Jakarta Faces 4.1 (WildFly, Payara, GlassFish, Open Liberty):**
```xml
<dependency>
    <groupId>io.github.jakartaboot</groupId>
    <artifactId>jakarta-boot-starter-faces</artifactId>
    <version>1.4.0-SNAPSHOT</version>
</dependency>
```

**Para Aplicações Web com Jakarta Faces 4.1 no Apache Tomcat 11+ (embarca Mojarra 4.1 + Expressly 6.0):**
```xml
<dependency>
    <groupId>io.github.jakartaboot</groupId>
    <artifactId>jakarta-boot-starter-faces-tomcat</artifactId>
    <version>1.4.0-SNAPSHOT</version>
</dependency>
```

### 2. Configure o `src/main/resources/application.properties`

```properties
jakarta.profiles.active=dev

# Banco de Dados Principal (Driver e Dialeto inferidos automaticamente)
jakarta.datasource.url=jdbc:postgresql://localhost:5432/vendas
jakarta.datasource.username=postgres
jakarta.datasource.password=${DB_PASSWORD:123456}
jakarta.datasource.pool.max-size=30

# Banco Secundário (Opcional - Multi-DataSource)
jakarta.datasource.auditoria.url=jdbc:postgresql://localhost:5432/auditoria
jakarta.datasource.auditoria.username=audit_user
jakarta.datasource.auditoria.password=${AUDIT_PASSWORD:secret}

# JPA & Virtual Threads (Java 21+)
jakarta.jpa.ddl-auto=validate
jakarta.threads.virtual.enabled=true

# Jakarta Faces 4.1 & i18n
jakarta.faces.project-stage=Development
jakarta.i18n.default-locale=pt-BR
jakarta.i18n.supported-locales=pt-BR,en-US

# Segurança OAuth2 / OIDC (APIs REST + Views Faces)
jakarta.security.oauth2.issuer-uri=https://exemplo.com
jakarta.security.oauth2.client-id=minha-app
```

### 3. Crie sua Entidade, Repositório Jakarta Data e Endpoint REST

```java
@Entity
public class Produto {
    @Id @GeneratedValue
    public Long id;

    @NotBlank(message = "{produto.nome.obrigatorio}")
    public String nome;
    public String categoria;
}

@Repository
public interface ProdutoRepository extends CrudRepository<Produto, Long> {
    List<Produto> findByCategoria(String categoria);
}

@Path("/produtos")
@ApplicationScoped
public class ProdutoResource {

    @Inject
    ProdutoRepository repository;

    @GET
    @RolesAllowed("USER")
    public List<Produto> listar() {
        return repository.findAll().toList();
    }
}
```

### 4. Execute em Modo Desenvolvimento com Live Reload

```bash
mvn package jakarta-boot:run -Dserver=wildfly -DserverHome=/opt/wildfly
```

Qualquer alteração em `.class`, `.properties`, `.xhtml`, `.css` ou `.js` dispara o *hot-reload* automático da aplicação.

---

## Matriz de Compatibilidade de Servidores

| Servidor | Versão Mínima | Starter Web / REST | Starter Jakarta Faces 4.1 | Subsistema de Pool Traduzido |
| :--- | :--- | :--- | :--- | :--- |
| **WildFly / JBoss EAP** | 35+ (JDK 21) | `jakarta-boot-starter-web` | `jakarta-boot-starter-faces` | IronJacamar / Agroal |
| **Payara Server** | 7+ (JDK 21) | `jakarta-boot-starter-web` | `jakarta-boot-starter-faces` | GlassFish Connection Pool |
| **Eclipse GlassFish** | 8+ (JDK 21) | `jakarta-boot-starter-web` | `jakarta-boot-starter-faces` | GlassFish Connection Pool |
| **Open Liberty** | 25+ (JDK 21) | `jakarta-boot-starter-web` | `jakarta-boot-starter-faces` | Liberty Connection Manager |
| **Apache Tomcat** | 11+ (JDK 21) | `jakarta-boot-starter-tomcat` | `jakarta-boot-starter-faces-tomcat` | HikariCP (Embarcado) |

---

## Reference Manual (Propriedades `jakarta.*`)

Todas as propriedades podem ser sobrescritas por **Variáveis de Ambiente** (ex: `JAKARTA_DATASOURCE_URL`) ou **System Properties** (`-Djakarta.datasource.url=...`).

### Core, Banco de Dados & Persistência


| Propriedade | Tipo | Padrão | Descrição |
| :--- | :--- | :--- | :--- |
| `jakarta.profiles.active` | `String` | *(vazio)* | Perfis ativos separados por vírgula (ex: `dev,prod`). Carrega `application-{profile}.properties`. |
| `jakarta.datasource.url` | `String` | *(obrigatório)* | URL JDBC do banco principal (PostgreSQL, MySQL, MariaDB, Oracle, SQL Server e H2). |
| `jakarta.datasource.username` | `String` | *(vazio)* | Usuário do banco de dados. |
| `jakarta.datasource.password` | `String` | *(vazio)* | Senha do banco de dados (mascarada automaticamente nos logs). |
| `jakarta.datasource.driver-class-name` | `String` | *(inferido)* | Classe do driver JDBC (inferida pela URL se omitida). |
| `jakarta.datasource.dialect` | `String` | *(inferido)* | Dialeto SQL/JPA (inferido automaticamente pela URL JDBC se omitido). |
| `jakarta.datasource.jndi-name` | `String` | `java:app/jdbc/default` | Nome JNDI onde o pool será registrado. |
| `jakarta.datasource.pool.min-size` | `Integer` | `5` | Tamanho mínimo do pool de conexões. |
| `jakarta.datasource.pool.max-size` | `Integer` | `20` | Tamanho máximo do pool de conexões. |
| `jakarta.datasource.pool.idle-timeout` | `Long` | `300000` | Tempo máximo (ms) de ociosidade antes de fechar a conexão. |
| `jakarta.datasource.pool.connection-timeout` | `Long` | `30000` | Tempo máximo (ms) de espera por uma conexão livre no pool. |
| `jakarta.jpa.ddl-auto` | `String` | `none` | Ação de DDL (`none`, `create`, `create-drop`, `drop`, `update`, `validate`). Bloqueia ações destrutivas em `prod`. |
| `jakarta.jpa.show-sql` | `Boolean` | `false` | Exibe comandos SQL gerados no log. |
| `jakarta.jpa.jta.enabled` | `Boolean` | `true` | Define se a unidade de persistência utilizará transações gerenciadas via JTA. |
| `jakarta.jpa.allow-destructive-ddl-in-prod` | `Boolean` | `false` | Sobrescreve a trava de segurança que bloqueia DDL destrutivo no perfil `prod`. |
| `jakarta.flyway.enabled` | `Boolean` | `true` *(se presente)* | Executa migrations Flyway antes do JPA. |
| `jakarta.flyway.locations` | `String` | `classpath:db/migration` | Caminho dos scripts SQL de migration do Flyway. |
| `jakarta.liquibase.enabled` | `Boolean` | `true` *(se presente)* | Executa migrations Liquibase antes do JPA. |
| `jakarta.liquibase.change-log` | `String` | `db/changelog/db.changelog-master.yaml` | Arquivo master changelog do Liquibase. |
| `jakarta.threads.virtual.enabled` | `Boolean` | `false` | Ativa *Virtual Threads* (Project Loom / Java 21) nos executores gerenciados. |


> **Multi-DataSource:** Para bancos adicionais, utilize `jakarta.datasource.<nome>.*` (ex: `jakarta.datasource.vendas.url=...`) e injete com `@Inject @Named("vendas") DataSource ds;` ou `@Repository(dataStore = "vendas")`.

### Jakarta Faces 4.1, Servlet & Internacionalização (i18n)

| Propriedade | Tipo | Padrão | Descrição |
| :--- | :--- | :--- | :--- |
| `jakarta.faces.project-stage` | `String` | `Production` | Estágio do Faces (`Production`, `Development`, `UnitTest`, `SystemTest`). Bloqueia `Development` em `prod`. |
| `jakarta.faces.state-saving-method` | `String` | `server` | Armazenamento de estado (`server` ou `client`). Em `prod`, `client` exige `state-encryption-key`. |
| `jakarta.faces.state-encryption-key` | `String` | *(vazio)* | Chave de criptografia obrigatória para estado `client` em produção. |
| `jakarta.faces.facelets-skip-comments` | `Boolean` | `false` (`true` em `prod`) | Remove comentários XML/HTML durante a renderização de templates `.xhtml`. |
| `jakarta.faces.facelets-refresh-period` | `Integer` | `2` | Intervalo em segundos para verificar alterações em templates Facelets (`-1` desativa). |
| `jakarta.faces.default-suffix` | `String` | `.xhtml` | Extensão padrão dos arquivos de view Facelets. |
| `jakarta.faces.interpret-empty-string-submitted-values-as-null` | `Boolean` | `false` | Converte strings vazias submetidas em formulários para `null`. |
| `jakarta.faces.datetimeconverter-default-timezone-is-system-timezone` | `Boolean` | `false` | Usa o fuso horário padrão da JVM no `f:convertDateTime` em vez de UTC. |
| `jakarta.faces.partial-state-saving` | `Boolean` | `true` | Habilita o salvamento parcial de estado (PSS) para reduzir consumo de memória. |
| `jakarta.faces.validate-empty-fields` | `String` | `auto` | Define se campos vazios passam pela validação Bean Validation (`auto`, `true`, `false`). |
| `jakarta.faces.validator.disable-default-bean-validator` | `Boolean` | `false` | Desativa o Bean Validator padrão do Jakarta Faces. |
| `jakarta.faces.validator.enable-validate-whole-bean` | `Boolean` | `false` | Habilita validação em nível de classe (`<f:validateWholeBean>`) no Faces 4.1. |
| `jakarta.faces.resource-excludes` | `String` | `.class .jsp .jspx .properties .yaml .yml .xml .sql` | Extensões bloqueadas na pasta de recursos do Faces (Hardening v1.4). |
| `jakarta.faces.welcome-files` | `String` | `index.xhtml` | Lista separada por vírgula de páginas iniciais para aplicações Jakarta Faces. |
| `jakarta.servlet.context-params.<param>` | `String` | *(vazio)* | Repassa qualquer parâmetro de inicialização diretamente ao `ServletContext` (ex: `primefaces.THEME`). |
| `jakarta.i18n.basename` | `String` | `messages` | Nome base dos arquivos `ResourceBundle` (`.properties`) carregados em UTF-8. |
| `jakarta.i18n.bundle-var` | `String` | `msg` | Variável exposta automaticamente no Expression Language (`#{msg['chave']}`) nas views Faces. |
| `jakarta.i18n.default-locale` | `String` | *(JVM default)* | Locale padrão da aplicação (ex: `pt-BR`). |
| `jakarta.i18n.supported-locales` | `String` | *(vazio)* | Lista separada por vírgula dos locales suportados (ex: `pt-BR,en-US`). |


### REST Problem Details (RFC 9457), Segurança & Health Checks


| Propriedade | Tipo | Padrão | Descrição |
| :--- | :--- | :--- | :--- |
| `jakarta.rest.problem-details.enabled` | `Boolean` | `true` | Ativa o `ExceptionMapper` global retornando `application/problem+json` (RFC 9457). |
| `jakarta.rest.problem-details.include-exception-details` | `Boolean` | `true` (`false` em `prod`) | Exibe detalhes internos da exceção no campo `detail`. |
| `jakarta.rest.problem-details.base-type-uri` | `String` | `about:blank` | URI base para documentação dos tipos de erro no campo `type`. |
| `jakarta.security.oauth2.issuer-uri` | `String` | *(vazio)* | URI do provedor OIDC (Keycloak, Auth0, Entra ID) para validação JWT e login OIDC. |
| `jakarta.security.oauth2.client-id` | `String` | *(vazio)* | Client ID (`aud` / `azp`) validado nos tokens JWT e fluxo OIDC. |
| `jakarta.security.oauth2.client-secret` | `String` | *(vazio)* | Client Secret para fluxo OIDC Authorization Code em views Jakarta Faces. |
| `jakarta.security.oauth2.redirect-uri` | `String` | *(vazio)* | URI de callback após autenticação no provedor OIDC. |
| `jakarta.security.fail-on-unconfigured-roles` | `Boolean` | `true` | Aborta a inicialização (*Fail-Closed*) se houver `@RolesAllowed`/`@DeclareRoles` sem `issuer-uri`. |
| `jakarta.security.headers.enabled` | `Boolean` | `true` | Injeta `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy` e `HSTS`. |
| `jakarta.security.headers.frame-options` | `String` | `SAMEORIGIN` | Valor do cabeçalho `X-Frame-Options` (`SAMEORIGIN`, `DENY` ou `disabled`). |
| `jakarta.security.headers.referrer-policy` | `String` | `strict-origin-when-cross-origin` | Política enviada no cabeçalho `Referrer-Policy`. |
| `jakarta.security.headers.content-security-policy` | `String` | *(vazio)* | Política `Content-Security-Policy` (CSP) customizada. |
| `jakarta.security.headers.hsts-enabled` | `Boolean` | `true` | Envia `Strict-Transport-Security` quando a requisição ocorrer via HTTPS. |
| `jakarta.server.forward-headers-strategy` | `String` | `none` | Estratégia de confiança para cabeçalhos `X-Forwarded-*` (`none`, `native`, `framework`). |
| `jakarta.health.cache-ttl` | `String` | `5s` | Tempo de cache dos checks de readiness dos DataSources (ex: `5s`, `2000ms`). |
| `jakarta.health.security.enabled` | `Boolean` | `true` em `prod` | Restringe acesso externo a `/health/*` a redes privadas/localhost ou roles configuradas. |
| `jakarta.health.security.roles` | `String` | *(vazio)* | Lista separada por vírgula de roles autorizadas a acessar `/health/live` e `/health/ready`. |


---

## Guias de Migração

### De Spring Boot para Jakarta Boot

| Conceito | Spring Boot | Jakarta Boot (Jakarta EE 11) |
| :--- | :--- | :--- |
| **Configuração de Banco** | `spring.datasource.url` | `jakarta.datasource.url` |
| **Pool Máximo** | `spring.datasource.hikari.maximum-pool-size` | `jakarta.datasource.pool.max-size` |
| **DDL JPA** | `spring.jpa.hibernate.ddl-auto` | `jakarta.jpa.ddl-auto` |
| **Virtual Threads** | `spring.threads.virtual.enabled=true` | `jakarta.threads.virtual.enabled=true` |
| **Segurança OIDC** | `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `jakarta.security.oauth2.issuer-uri` |
| **Repositórios** | `org.springframework.data.repository.CrudRepository` | `jakarta.data.repository.CrudRepository` |
| **Endpoints REST** | `@RestController` / `@GetMapping` | `@Path` / `@GET` (Jakarta REST) |
| **Injeção de Dependência** | `@Autowired` / `@Qualifier("x")` | `@Inject` / `@Named("x")` (Jakarta CDI) |

### De Jakarta EE Tradicional para Jakarta Boot

1. **Remova** `src/main/resources/META-INF/persistence.xml`, `web.xml` e `faces-config.xml`.
2. **Remova** descritores proprietários de servidor (`glassfish-resources.xml`, blocos `<datasource>` do `standalone.xml`, `<Resource>` do `context.xml`).
3. **Adicione** `jakarta-boot-starter-web` ou `jakarta-boot-starter-faces` ao seu `pom.xml` e centralize toda a configuração em `src/main/resources/application.properties`.

---

## Arquitetura do Projeto (Módulos)

```text
jakarta-boot/
├── jakarta-boot-api                  # Contratos SPI (ServerAdapter), modelos e exceções
├── jakarta-boot-core                 # Motor CDI Lite, Config, JPA, Data, Faces, i18n, RFC 9457, Health e Security
├── jakarta-boot-server-adapters      # Implementações SPI (WildFly, Payara, GlassFish, Open Liberty, Tomcat)
├── jakarta-boot-starter-web          # Starter REST/Core para servidores Jakarta EE 11 completos
├── jakarta-boot-starter-tomcat       # Starter REST/Core autocontido para Apache Tomcat 11+
├── jakarta-boot-starter-faces        # Starter Jakarta Faces 4.1 para servidores Jakarta EE 11 completos
├── jakarta-boot-starter-faces-tomcat # Starter Jakarta Faces 4.1 autocontido para Apache Tomcat 11+
├── jakarta-boot-maven-plugin         # Plugin Maven com Dev Mode e Live Reload (.class, .xhtml, .css, .js)
├── docs/                             # Jakarta Boot Initializr (GitHub Pages), Guias e ADRs (v1.4)
├── .gitignore                        # Arquivos ignorados (Maven, IDEs, bancos locais)
└── LICENSE                           # Apache License 2.0

```

---

## Compilação e Testes

Para compilar todos os módulos e verificar a cobertura de testes unitários (exigência mínima de 85% via JaCoCo):

```bash
mvn clean test verify
```
## Licença

Distribuído sob a **Apache License 2.0**. Veja o arquivo [LICENSE](LICENSE) para mais detalhes.
