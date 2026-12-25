package io.github.jakartaboot.core.web;

import javax.naming.Context;
import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import javax.naming.spi.InitialContextFactory;
import java.lang.reflect.Proxy;
import java.util.Hashtable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class NarayanaJndiContextFactory implements InitialContextFactory {

    private static final Map<String, Object> BINDINGS = new ConcurrentHashMap<>();

    public static void bind(String name, Object value) {
        BINDINGS.put(name, value);
    }

    @Override
    public Context getInitialContext(Hashtable<?, ?> environment) {
        return (Context) Proxy.newProxyInstance(
                Context.class.getClassLoader(),
                new Class<?>[] { Context.class },
                (proxy, method, args) -> {
                    if ("lookup".equals(method.getName()) && args != null && args.length == 1) {
                        String key = String.valueOf(args[0]);
                        Object val = BINDINGS.get(key);
                        if (val != null) {
                            return val;
                        }
                        throw new NameNotFoundException(key);
                    }
                    if ("close".equals(method.getName())) {
                        return null;
                    }
                    throw new NamingException("Operação JNDI não suportada: " + method.getName());
                });
    }
}
