package io.github.jakartaboot.core.i18n;

import io.github.jakartaboot.core.config.BootConfiguration;
import jakarta.el.ELContext;
import jakarta.el.ELResolver;
import jakarta.faces.context.FacesContext;

import java.util.Locale;
import java.util.Objects;

/**
 * ELResolver automático que disponibiliza {@code #{msg}} (ou {@code jakarta.i18n.bundle-var})
 * nas views Jakarta Faces sem necessidade de {@code faces-config.xml} (RF11).
 */
public class I18nElResolver extends ELResolver {

    private final MessageBundleResolver resolver;

    public I18nElResolver() {
        this(new MessageBundleResolver(new BootConfiguration()));
    }

    public I18nElResolver(MessageBundleResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public Object getValue(ELContext context, Object base, Object property) {
        if (base == null && Objects.equals(resolver.getBundleVar(), property)) {
            context.setPropertyResolved(true);
            return new I18nMessageMap(resolver, resolveCurrentLocale());
        }
        return null;
    }

    @Override
    public Class<?> getType(ELContext context, Object base, Object property) {
        if (base == null && Objects.equals(resolver.getBundleVar(), property)) {
            context.setPropertyResolved(true);
            return I18nMessageMap.class;
        }
        return null;
    }

    @Override
    public void setValue(ELContext context, Object base, Object property, Object value) {
    }

    @Override
    public boolean isReadOnly(ELContext context, Object base, Object property) {
        if (base == null && Objects.equals(resolver.getBundleVar(), property)) {
            context.setPropertyResolved(true);
            return true;
        }
        return false;
    }

    @Override
    public Class<?> getCommonPropertyType(ELContext context, Object base) {
        return base == null ? String.class : null;
    }

    Locale resolveCurrentLocale() {
        try {
            FacesContext facesContext = FacesContext.getCurrentInstance();
            if (facesContext != null) {
                if (facesContext.getViewRoot() != null && facesContext.getViewRoot().getLocale() != null) {
                    return facesContext.getViewRoot().getLocale();
                }
                if (facesContext.getExternalContext() != null && facesContext.getExternalContext().getRequestLocale() != null) {
                    return facesContext.getExternalContext().getRequestLocale();
                }
            }
        } catch (Throwable ignored) {
            // Ambiente sem Faces ativo (ex: testes unitários isolados ou REST)
        }
        return resolver.getDefaultLocale();
    }
}
