package io.github.jakartaboot.core.data;

import jakarta.data.Limit;
import jakarta.data.Order;
import jakarta.data.Sort;
import jakarta.data.page.Page;
import jakarta.data.page.PageRequest;
import jakarta.data.repository.Param;
import jakarta.data.repository.Query;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Executa métodos de repositório anotados com {@link Query} (JPQL e JDQL).
 */
final class JpqlQueryExecutor {

    private static final Pattern FROM_PATTERN = Pattern.compile("(?i)\\bFROM\\s+[\\w.]+\\s+(?:AS\\s+)?(\\w+)");

    private JpqlQueryExecutor() {}

    static Object execute(EntityManager em, Class<?> entityType, Method method, Object[] args) {
        String rawQuery = method.getAnnotation(Query.class).value().trim();
        String jpql = normalizeJdql(rawQuery, entityType);
        String upper = jpql.toUpperCase();

        // Bulk UPDATE ou DELETE
        if (upper.startsWith("UPDATE ") || upper.startsWith("DELETE ")) {
            var updateQuery = em.createQuery(jpql);
            bindParameters(updateQuery, method, args);
            int affected = updateQuery.executeUpdate();
            return convertBulkReturn(affected, method.getReturnType());
        }

        // Coleta parâmetros especiais (Limit, PageRequest, Sort, Order)
        Limit limit = null;
        PageRequest pageRequest = null;
        List<Sort<?>> sorts = new ArrayList<>();

        if (args != null) {
            for (Object arg : args) {
                switch (arg) {
                    case Limit l -> limit = l;
                    case PageRequest pr -> pageRequest = pr;
                    case Sort<?> s -> sorts.add(s);
                    case Order<?> o -> sorts.addAll(o.sorts());
                    case null, default -> {}
                }
            }
        }

        // Aplica ordenação dinâmica se houver Sort/Order
        if (!sorts.isEmpty()) {
            jpql = appendOrderBy(jpql, sorts);
        }

        Class<?> queryResultType = resolveQueryResultType(method.getReturnType(), entityType);
        TypedQuery<?> query = em.createQuery(jpql, queryResultType);
        bindParameters(query, method, args);

        // Paginação com PageRequest -> retorna SimplePage
        if (pageRequest != null || Page.class.isAssignableFrom(method.getReturnType())) {
            if (pageRequest == null) {
                pageRequest = PageRequest.ofPage(1);
            }
            int offset = (int) ((pageRequest.page() - 1) * pageRequest.size());
            query.setFirstResult(offset);
            query.setMaxResults(pageRequest.size());

            List<?> content = query.getResultList();
            long total = pageRequest.requestTotal() ? executeCount(em, jpql, method, args) : -1L;
            return new SimplePage<>(content, pageRequest, total);
        }

        // Paginação com Limit
        if (limit != null) {
            query.setFirstResult((int) (limit.startAt() - 1));
            query.setMaxResults(limit.maxResults());
        }

        return formatReturn(query, method.getReturnType());
    }

    private static String normalizeJdql(String rawQuery, Class<?> entityType) {
        String upper = rawQuery.toUpperCase();
        if (upper.startsWith("SELECT ") || upper.startsWith("UPDATE ") || upper.startsWith("DELETE ")) {
            return rawQuery;
        }
        if (upper.startsWith("FROM ")) {
            return "SELECT e " + rawQuery;
        }
        // JDQL abreviado (ex: "WHERE e.status = :status" ou "ORDER BY e.id DESC")
        return "SELECT e FROM " + entityType.getSimpleName() + " e " + rawQuery;
    }

    private static String appendOrderBy(String jpql, List<Sort<?>> sorts) {
        String alias = extractAlias(jpql);
        StringBuilder sb = new StringBuilder(jpql);
        sb.append(jpql.toUpperCase().contains(" ORDER BY ") ? ", " : " ORDER BY ");

        for (int i = 0; i < sorts.size(); i++) {
            if (i > 0) sb.append(", ");
            Sort<?> s = sorts.get(i);
            String prop = s.ignoreCase() ? "LOWER(" + alias + "." + s.property() + ")" : alias + "." + s.property();
            sb.append(prop).append(s.isAscending() ? " ASC" : " DESC");
        }
        return sb.toString();
    }

    private static String extractAlias(String jpql) {
        Matcher m = FROM_PATTERN.matcher(jpql);
        return m.find() ? m.group(1) : "e";
    }

    private static void bindParameters(jakarta.persistence.Query query, Method method, Object[] args) {
        if (args == null) return;
        Parameter[] parameters = method.getParameters();
        int positionalIndex = 1;

        for (int i = 0; i < parameters.length; i++) {
            Object val = args[i];
            if (val instanceof Limit || val instanceof PageRequest || val instanceof Sort || val instanceof Order) {
                continue;
            }
            Param paramAnn = parameters[i].getAnnotation(Param.class);
            if (paramAnn != null) {
                query.setParameter(paramAnn.value(), val);
            } else {
                // Tenta por nome do parâmetro (se compilado com -parameters) ou posicional (?1, ?2...)
                try {
                    query.setParameter(parameters[i].getName(), val);
                } catch (IllegalArgumentException ignored) {
                    query.setParameter(positionalIndex++, val);
                }
            }
        }
    }

    private static long executeCount(EntityManager em, String jpql, Method method, Object[] args) {
        String countJpql = jpql.replaceFirst("(?i)^SELECT\\s+.+?\\s+FROM\\s+", "SELECT COUNT(*) FROM ")
                               .replaceFirst("(?i)\\s+ORDER\\s+BY\\s+.+$", "");
        TypedQuery<Long> countQuery = em.createQuery(countJpql, Long.class);
        bindParameters(countQuery, method, args);
        return countQuery.getSingleResult();
    }

    private static Class<?> resolveQueryResultType(Class<?> returnType, Class<?> entityType) {
        if (returnType == Long.class || returnType == long.class) return Long.class;
        if (returnType == Integer.class || returnType == int.class) return Integer.class;
        if (returnType == Boolean.class || returnType == boolean.class) return Boolean.class;
        if (returnType == String.class) return String.class;
        return entityType;
    }

    private static Object formatReturn(TypedQuery<?> query, Class<?> returnType) {
        if (Stream.class.isAssignableFrom(returnType)) {
            return query.getResultStream();
        }
        if (List.class.isAssignableFrom(returnType) || Iterable.class.equals(returnType)) {
            return query.getResultList();
        }
        if (Optional.class.isAssignableFrom(returnType)) {
            List<?> list = query.setMaxResults(1).getResultList();
            return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
        }
        List<?> list = query.setMaxResults(1).getResultList();
        return list.isEmpty() ? null : list.get(0);
    }

    private static Object convertBulkReturn(int affected, Class<?> returnType) {
        if (returnType == void.class || returnType == Void.class) return null;
        if (returnType == long.class || returnType == Long.class) return (long) affected;
        if (returnType == boolean.class || returnType == Boolean.class) return affected > 0;
        return affected;
    }
}
