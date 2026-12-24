# Jakarta Boot 1.4 — Guia de Arquitetura e ADRs

## 1. Visão Geral dos Módulos

* `jakarta-boot-api`: Contratos públicos, records de configuração (`DataSourceConfig`), exceções (`JakartaBootException`) e SPI `ServerAdapter`.
* `jakarta-boot-core`: Implementação principal baseada em CDI Lite (`BuildCompatibleExtension`), inicialização Servlet (`JakartaBootServletContainerInitializer`), i18n, Problem Details RFC 9457, Health Check e guardrails de segurança.
* `jakarta-boot-server-adapters`: Adaptadores específicos para tradução de propriedades de pool e dialetos (WildFly, Payara, GlassFish, Open Liberty, Tomcat).
* `jakarta-boot-starter-*`: POMs agregadores sem código Java que compõem as dependências para servidores EE completos ou Tomcat embarcado.
* `jakarta-boot-maven-plugin`: Goal `jakarta-boot:run` com `LiveReloadWatcher` baseado em Java NIO `WatchService` e Virtual Threads.

## 2. Registros de Decisão Arquitetural (ADRs)

### ADR-001: Uso de CDI Lite (`BuildCompatibleExtension`) em vez de Portable Extensions
* **Contexto:** Precisamos descobrir `@Entity`, `@Repository` (Jakarta Data 1.0) e `@RolesAllowed` durante a inicialização sem depender de reflexão pesada em runtime.
* **Decisão:** Utilizar `jakarta.enterprise.inject.build.compatible.spi.BuildCompatibleExtension` com fases `@Enhancement`, `@Synthesis` e `@Validation`.
* **Consequência:** Compatibilidade nativa com Weld 6 (Jakarta EE 11) e suporte futuro a compilação AOT/GraalVM.

### ADR-002: Zero Dependências de Serialização JSON no Core
* **Contexto:** Evitar conflitos de versão entre Jackson, JSON-B (Yasson) e Gson nos servidores de aplicação.
* **Decisão:** `ProblemDetail` e `HealthReport` geram payloads JSON diretamente com escape seguro de caracteres de controle, garantindo zero dependências transitivas extras no `jakarta-boot-core`.

### ADR-003: Security by Default e Fail-Closed
* **Contexto:** Aplicações frequentemente vão para produção com `ddl-auto=create`, `PROJECT_STAGE=Development` ou anotações `@RolesAllowed` sem provedor de identidade ativo.
* **Decisão:** Validar invariantes de segurança na fase `@Validation` do CDI e na inicialização do `ServletContext`, abortando o startup antes de expor portas HTTP.

### ADR-004: Cobertura Mínima de 85% via JaCoCo
* **Decisão:** O build Maven falha automaticamente (`jacoco:check`) se qualquer módulo ficar abaixo de 85% de cobertura de instruções/linhas. Novas features devem incluir testes unitários isolados usando `BootConfigurationTestHelper` e stubs leves das APIs Jakarta.
