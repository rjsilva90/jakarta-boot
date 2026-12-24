package io.github.jakartaboot.core.data;

public record JakartaDataRepositoryMetadata(String repositoryClassName, String dataStore) {
    public String resolvedUnitName() {
        return (dataStore == null || dataStore.isBlank()) ? "default" : dataStore;
    }
}
