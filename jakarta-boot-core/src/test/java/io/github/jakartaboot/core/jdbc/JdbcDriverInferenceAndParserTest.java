package io.github.jakartaboot.core.jdbc;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.core.config.BootConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.*;

class JdbcDriverInferenceAndParserTest {

    @Test
    void deveInferirDriversEDialetosCorretamente() {
        assertThat(JdbcDriverInference.inferFromUrl("jdbc:postgresql://localhost:5432/db").driverClassName())
                .isEqualTo("org.postgresql.Driver");
        assertThat(JdbcDriverInference.inferFromUrl("jdbc:mysql://localhost:3306/db").driverClassName())
                .isEqualTo("com.mysql.cj.jdbc.Driver");
        assertThat(JdbcDriverInference.inferFromUrl("jdbc:mariadb://localhost:3306/db").driverClassName())
                .isEqualTo("org.mariadb.jdbc.Driver");
        assertThat(JdbcDriverInference.inferFromUrl("jdbc:oracle:thin:@localhost:1521:xe").driverClassName())
                .isEqualTo("oracle.jdbc.OracleDriver");
        assertThat(JdbcDriverInference.inferFromUrl("jdbc:sqlserver://localhost:1433;databaseName=db").driverClassName())
                .isEqualTo("com.microsoft.sqlserver.jdbc.SQLServerDriver");
    }

    @Test
    void deveParsearMultiplosDataSourcesComConfiguracoesDePool() {
        Properties props = new Properties();
        // Default
        props.setProperty("jakarta.datasource.url", "jdbc:postgresql://localhost:5432/vendas");
        props.setProperty("jakarta.datasource.username", "admin");
        props.setProperty("jakarta.datasource.pool.max-size", "30");

        // Secundário: auditoria
        props.setProperty("jakarta.datasource.auditoria.url", "jdbc:mysql://localhost:3306/audit");
        props.setProperty("jakarta.datasource.auditoria.username", "audit_user");

        BootConfiguration config = createConfigFromProps(props);
        List<DataSourceConfig> dataSources = DataSourceConfigParser.parseAll(config);

        assertThat(dataSources).hasSize(2);

        DataSourceConfig primary = dataSources.get(0);
        assertThat(primary.isDefault()).isTrue();
        assertThat(primary.jndiName()).isEqualTo("java:app/jdbc/default");
        assertThat(primary.maxPoolSize()).isEqualTo(30);
        assertThat(primary.driverClassName()).isEqualTo("org.postgresql.Driver");

        DataSourceConfig audit = dataSources.get(1);
        assertThat(audit.name()).isEqualTo("auditoria");
        assertThat(audit.jndiName()).isEqualTo("java:app/jdbc/auditoria");
        assertThat(audit.driverClassName()).isEqualTo("com.mysql.cj.jdbc.Driver");
        assertThat(audit.maxPoolSize()).isEqualTo(20); // default
    }

    @Test
    void deveFalharQuandoConfiguracaoDePoolForInvalida() {
        Properties props = new Properties();
        props.setProperty("jakarta.datasource.url", "jdbc:h2:mem:test");
        props.setProperty("jakarta.datasource.pool.min-size", "50");
        props.setProperty("jakarta.datasource.pool.max-size", "10");

        BootConfiguration config = createConfigFromProps(props);

        assertThatThrownBy(() -> DataSourceConfigParser.parseAll(config))
                .isInstanceOf(JakartaBootException.class)
                .hasMessageContaining("Configuração de pool inválida");
    }

    private BootConfiguration createConfigFromProps(Properties props) {
        try {
            var constructor = BootConfiguration.class.getDeclaredConstructor(Properties.class, Map.class, ClassLoader.class);
            constructor.setAccessible(true);
            return constructor.newInstance(props, Map.of(), null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
