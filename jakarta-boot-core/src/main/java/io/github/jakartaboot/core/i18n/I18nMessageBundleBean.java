package io.github.jakartaboot.core.i18n;

import jakarta.enterprise.context.RequestScoped;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Inject;
import java.util.AbstractMap;
import java.util.Locale;
import java.util.Set;

@RequestScoped
public class I18nMessageBundleBean extends AbstractMap<String, String> {

    @Inject
    private MessageBundleResolver resolver;

    public I18nMessageBundleBean() {
    }

    public I18nMessageBundleBean(MessageBundleResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public String get(Object key) {
        if (key == null) {
            return null;
        }
        return resolver.getMessage(key.toString(), resolveCurrentLocale());
    }

    @Override
    public Set<Entry<String, String>> entrySet() {
        return Set.of();
    }

    private Locale resolveCurrentLocale() {
        try {
            FacesContext facesContext = FacesContext.getCurrentInstance();
            if (facesContext != null) {
                if (facesContext.getViewRoot() != null && facesContext.getViewRoot().getLocale() != null) {
                    return facesContext.getViewRoot().getLocale();
                }
                if (facesContext.getExternalContext() != null
                        && facesContext.getExternalContext().getRequestLocale() != null) {
                    return facesContext.getExternalContext().getRequestLocale();
                }
            }
        } catch (Throwable ignored) {
        }
        return resolver.getDefaultLocale();
    }
}
