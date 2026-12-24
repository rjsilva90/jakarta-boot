package io.github.jakartaboot.core.cdi;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.i18n.MessageBundleResolver;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.build.compatible.spi.Parameters;
import jakarta.enterprise.inject.build.compatible.spi.SyntheticBeanCreator;

public class MessageBundleResolverCreator implements SyntheticBeanCreator<MessageBundleResolver> {

    @Override
    public MessageBundleResolver create(Instance<Object> lookup, Parameters params) {
        BootConfiguration config = lookup.select(BootConfiguration.class).get();
        return new MessageBundleResolver(config);
    }
}
