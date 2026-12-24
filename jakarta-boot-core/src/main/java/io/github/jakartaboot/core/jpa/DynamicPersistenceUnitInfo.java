package io.github.jakartaboot.core.jpa;

import jakarta.persistence.SharedCacheMode;
import jakarta.persistence.ValidationMode;
import jakarta.persistence.spi.ClassTransformer;
import jakarta.persistence.spi.PersistenceUnitInfo;
import jakarta.persistence.spi.PersistenceUnitTransactionType;

import javax.sql.DataSource;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

public final class DynamicPersistenceUnitInfo implements PersistenceUnitInfo {

    private final String persistenceUnitName;
    private final DataSource jtaDataSource;
    private final DataSource nonJtaDataSource;
    private final List<String> managedClassNames;
    private final Properties properties;
    private final PersistenceUnitTransactionType transactionType;
    private final ClassLoader classLoader;

    public DynamicPersistenceUnitInfo(
            String persistenceUnitName,
            DataSource dataSource,
            boolean useJta,
            List<String> managedClassNames,
            Properties properties,
            ClassLoader classLoader) {
        this.persistenceUnitName = persistenceUnitName;
        this.transactionType = useJta ? PersistenceUnitTransactionType.JTA
                : PersistenceUnitTransactionType.RESOURCE_LOCAL;
        this.jtaDataSource = useJta ? dataSource : null;
        this.nonJtaDataSource = useJta ? null : dataSource;
        this.managedClassNames = List.copyOf(managedClassNames);
        this.properties = properties;
        this.classLoader = classLoader != null ? classLoader : Thread.currentThread().getContextClassLoader();
    }

    @Override
    public String getPersistenceUnitName() {
        return persistenceUnitName;
    }

    @Override
    public String getPersistenceProviderClassName() {
        return null; // Permite descoberta automática pelo PersistenceProviderResolver do Jakarta EE
                     // 11
    }

    @Override
    public PersistenceUnitTransactionType getTransactionType() {
        return transactionType;
    }

    @Override
    public DataSource getJtaDataSource() {
        return jtaDataSource;
    }

    @Override
    public DataSource getNonJtaDataSource() {
        return nonJtaDataSource;
    }

    @Override
    public List<String> getMappingFileNames() {
        return Collections.emptyList();
    }

    @Override
    public List<URL> getJarFileUrls() {
        return Collections.emptyList();
    }

    @Override
    public URL getPersistenceUnitRootUrl() {
        return classLoader.getResource("");
    }

    @Override
    public List<String> getManagedClassNames() {
        return managedClassNames;
    }

    @Override
    public boolean excludeUnlistedClasses() {
        return true;
    }

    @Override
    public SharedCacheMode getSharedCacheMode() {
        return SharedCacheMode.UNSPECIFIED;
    }

    @Override
    public ValidationMode getValidationMode() {
        return ValidationMode.AUTO;
    }

    @Override
    public Properties getProperties() {
        return properties;
    }

    @Override
    public String getPersistenceXMLSchemaVersion() {
        return "3.2";
    }

    @Override
    public ClassLoader getClassLoader() {
        return classLoader;
    }

    @Override
    public void addTransformer(ClassTransformer transformer) {
        // No-op em ambientes sem instrumentação dinâmica de bytecode
    }

    @Override
    public ClassLoader getNewTempClassLoader() {
        return classLoader;
    }

    @Override
    public List<String> getQualifierAnnotationNames() {
        return new ArrayList<>();
    }

    @Override
    public String getScopeAnnotationName() {
        return null;
    }
}
