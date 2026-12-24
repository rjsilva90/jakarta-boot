package io.github.jakartaboot.core.data;

import io.github.jakartaboot.api.JakartaBootException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;

import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Stream;

public final class JakartaDataRepositoryProxyFactory {

    private JakartaDataRepositoryProxyFactory() {}

    @SuppressWarnings("unchecked")
    public static <T> T createProxy(Class<T> repositoryInterface, EntityManager em) {
        Class<?> entityType = resolveEntityType(repositoryInterface);
        return (T) Proxy.newProxyInstance(
                repositoryInterface.getClassLoader(),
                new Class<?>[]{repositoryInterface},
                new RepositoryInvocationHandler(entityType, em)
        );
    }

    private static Class<?> resolveEntityType(Class<?> repoInterface) {
        for (Type genericInterface : repoInterface.getGenericInterfaces()) {
            if (genericInterface instanceof ParameterizedType pt) {
                Type[] args = pt.getActualTypeArguments();
                if (args.length > 0 && args[0] instanceof Class<?> clazz) {
                    return clazz;
                }
            }
        }
        throw new JakartaBootException("Não foi possível determinar o tipo da entidade para o repositório: " + repoInterface.getName());
    }

    private record RepositoryInvocationHandler(Class<?> entityType, EntityManager em) implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();

            if (method.getDeclaringClass() == Object.class) {
                return switch (name) {
                    case "toString" -> "JakartaBootRepositoryProxy[" + entityType.getSimpleName() + "]";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> method.invoke(this, args);
                };
            }

            return switch (name) {
                case "save" -> saveEntity(args[0]);
                case "findAll" -> findAll(method.getReturnType());
                case "findById" -> Optional.ofNullable(em.find(entityType, args[0]));
                case "delete" -> { removeEntity(args[0]); yield null; }
                case "deleteById" -> { deleteById(args[0]); yield null; }
                case "count" -> em.createQuery("SELECT COUNT(e) FROM " + entityType.getSimpleName() + " e", Long.class).getSingleResult();
                default -> {
                    if (name.startsWith("findBy") && args != null && args.length == 1) {
                        yield executeFindBy(name.substring("findBy".length()), args[0]);
                    }
                    throw new UnsupportedOperationException("Método de repositório não suportado: " + name);
                }
            };
        }

        private Object saveEntity(Object entity) {
            Object id = extractId(entity);
            if (id == null) {
                em.persist(entity);
                return entity;
            }
            return em.merge(entity);
        }

        private void removeEntity(Object entity) {
            em.remove(em.contains(entity) ? entity : em.merge(entity));
        }

        private void deleteById(Object id) {
            Object found = em.find(entityType, id);
            if (found != null) {
                em.remove(found);
            }
        }

        private Object findAll(Class<?> returnType) {
            List<?> list = em.createQuery("SELECT e FROM " + entityType.getSimpleName() + " e", entityType).getResultList();
            return Stream.class.isAssignableFrom(returnType) ? list.stream() : list;
        }

        private List<?> executeFindBy(String rawField, Object value) {
            String fieldName = Character.toLowerCase(rawField.charAt(0)) + rawField.substring(1);
            String jpql = "SELECT e FROM " + entityType.getSimpleName() + " e WHERE e." + fieldName + " = :val";
            return em.createQuery(jpql, entityType)
                    .setParameter("val", value)
                    .getResultList();
        }

        private Object extractId(Object entity) {
            for (Field field : entityType.getDeclaredFields()) {
                if (field.isAnnotationPresent(Id.class)) {
                    try {
                        field.setAccessible(true);
                        return field.get(entity);
                    } catch (IllegalAccessException e) {
                        throw new JakartaBootException("Erro ao ler @Id de " + entityType.getName(), e);
                    }
                }
            }
            return null;
        }
    }
}
