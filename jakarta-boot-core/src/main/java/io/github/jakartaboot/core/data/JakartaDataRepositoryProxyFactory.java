package io.github.jakartaboot.core.data;

import io.github.jakartaboot.api.JakartaBootException;
import jakarta.data.repository.Delete;
import jakarta.data.repository.Insert;
import jakarta.data.repository.Query;
import jakarta.data.repository.Save;
import jakarta.data.repository.Update;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Proxy;
import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class JakartaDataRepositoryProxyFactory {

    private JakartaDataRepositoryProxyFactory() {
    }

    @SuppressWarnings("unchecked")
    public static <T> T createProxy(Class<T> repositoryInterface, EntityManager em) {
        Class<?> entityType = resolveEntityType(repositoryInterface);
        return (T) Proxy.newProxyInstance(
                repositoryInterface.getClassLoader(),
                new Class<?>[] { repositoryInterface },
                new RepositoryInvocationHandler(entityType, em));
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
        throw new JakartaBootException(
                "Não foi possível determinar o tipo da entidade para o repositório: " + repoInterface.getName());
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

            // 1. Métodos default da interface (Java 16+)
            if (method.isDefault()) {
                return InvocationHandler.invokeDefault(proxy, method, args);
            }

            // 2. Consultas explícitas com @Query (JPQL ou JDQL)
            if (method.isAnnotationPresent(Query.class)) {
                return JpqlQueryExecutor.execute(em, entityType, method, args);
            }

            // 3. Consultas com @Find ou derivadas pelo nome (findBy..., countBy...,
            // existsBy..., deleteBy...)
            if (CriteriaMethodExecutor.supports(method)) {
                return CriteriaMethodExecutor.execute(em, entityType, method, args);
            }

            // 4. Anotações de ciclo de vida (@Insert, @Update, @Save, @Delete)
            if (method.isAnnotationPresent(Insert.class)) {
                return formatLifecycleReturn(persistAll(args[0], true), method.getReturnType());
            }
            if (method.isAnnotationPresent(Update.class)) {
                return formatLifecycleReturn(mergeAll(args[0]), method.getReturnType());
            }
            if (method.isAnnotationPresent(Save.class)) {
                return formatLifecycleReturn(persistAll(args[0], false), method.getReturnType());
            }
            if (method.isAnnotationPresent(Delete.class) && !name.equals("deleteById")) {
                removeAll(args[0]);
                return null;
            }

            return switch (name) {
                case "save", "saveAll" -> persistAll(args[0], false);
                case "insert", "insertAll" -> persistAll(args[0], true);
                case "update", "updateAll" -> mergeAll(args[0]);
                case "findAll" -> (args != null && args.length > 0)
                        ? CriteriaMethodExecutor.execute(em, entityType, method, args)
                        : findAll(method.getReturnType());
                case "findById" -> Optional.ofNullable(em.find(entityType, args[0]));
                case "delete", "deleteAll" -> {
                    removeAll(args[0]);
                    yield null;
                }
                case "deleteById" -> {
                    deleteById(args[0]);
                    yield null;
                }
                case "count" ->
                    em.createQuery("SELECT COUNT(e) FROM " + entityType.getSimpleName() + " e", Long.class)
                            .getSingleResult();
                default -> throw new UnsupportedOperationException("Método de repositório não suportado: " + name);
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
            List<?> list = em.createQuery("SELECT e FROM " + entityType.getSimpleName() + " e", entityType)
                    .getResultList();
            return Stream.class.isAssignableFrom(returnType) ? list.stream() : list;
        }

        private Object extractId(Object entity) {
            for (Class<?> c = entityType; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field field : c.getDeclaredFields()) {
                    if (field.isAnnotationPresent(Id.class) || field.isAnnotationPresent(EmbeddedId.class)) {
                        try {
                            field.setAccessible(true);
                            return field.get(entity);
                        } catch (IllegalAccessException e) {
                            throw new JakartaBootException("Erro ao ler @Id de " + entityType.getName(), e);
                        }
                    }
                }
            }
            return null;
        }

        private Object persistAll(Object target, boolean forceInsert) {
            if (target instanceof Iterable<?> items) {
                List<Object> result = new ArrayList<>();
                for (Object item : items) {
                    if (forceInsert) {
                        em.persist(item);
                        result.add(item);
                    } else {
                        result.add(saveEntity(item));
                    }
                }
                return result;
            }
            if (forceInsert) {
                em.persist(target);
                return target;
            }
            return saveEntity(target);
        }

        private Object mergeAll(Object target) {
            if (target instanceof Iterable<?> items) {
                List<Object> result = new ArrayList<>();
                for (Object item : items) {
                    result.add(em.merge(item));
                }
                return result;
            }
            return em.merge(target);
        }

        private void removeAll(Object target) {
            if (target instanceof Iterable<?> items) {
                for (Object item : items) {
                    removeEntity(item);
                }
            } else {
                removeEntity(target);
            }
        }

        private Object formatLifecycleReturn(Object result, Class<?> returnType) {
            return (returnType == void.class || returnType == Void.class) ? null : result;
        }

    }
}
