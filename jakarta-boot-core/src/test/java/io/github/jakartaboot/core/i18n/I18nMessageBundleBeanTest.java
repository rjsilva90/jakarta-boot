package io.github.jakartaboot.core.i18n;

import io.github.jakartaboot.core.config.BootConfiguration;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class I18nMessageBundleBeanTest {

    @Test
    void deveResolverMensagensENulosCorretamente() throws Exception {
        I18nMessageBundleBean bean = new I18nMessageBundleBean();
        MessageBundleResolver resolver = new MessageBundleResolver(new BootConfiguration());

        Field resolverField = I18nMessageBundleBean.class.getDeclaredField("resolver");
        resolverField.setAccessible(true);
        resolverField.set(bean, resolver);

        assertThat(bean.get(null)).isNull();
        assertThat(bean.get("chave.inexistente")).isEqualTo("???chave.inexistente???");
        assertThat(bean.entrySet()).isEmpty();
    }
}
