package io.github.jakartaboot.core.data;

import jakarta.data.Limit;
import jakarta.data.Order;
import jakarta.data.Sort;
import jakarta.data.page.Page;
import jakarta.data.page.PageRequest;
import jakarta.data.repository.By;
import jakarta.data.repository.Find;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.*;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.*;
import java.util.stream.Stream;

/**
 * Executa métodos anotados com {@link Find} e consultas derivadas pelo nome
 * ({@code findBy...}, {@code countBy...}, {@code existsBy...},
 * {@code deleteBy...})
 * utilizando a API {@link CriteriaBuilder} padrão do Jakarta Persistence 3.2.
 */
final class CriteriaMethodExecutor {

    private CriteriaMethodExecutor() {
    }

    static boolean supports(Method method) {
        if (method.isAnnotationPresent(Find.class))
            return true;
        String name = method.getName();
        return name.startsWith("findBy") || name.startsWith("findAllBy")
                || name.startsWith("countBy") || name.startsWith("existsBy")
                || (name.startsWith("deleteBy") && !name.equals("deleteById"));
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    static Object execute(EntityManager em, Class<?> entityType, Method method, Object[] args) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        String name = method.getName();

        // Coleta parâmetros especiais (Limit, PageRequest, Sort, Order) e argumentos de
        // filtro
        Limit limit = null;
        PageRequest pageRequest = null;
        List<Sort<?>> sorts = new ArrayList<>();
        List<Object> filterArgs = new ArrayList<>();
        List<Parameter> filterParams = new ArrayList<>();

        Parameter[] parameters = method.getParameters();
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case Limit l -> limit = l;
                    case PageRequest pr -> pageRequest = pr;
                    case Sort<?> s -> sorts.add(s);
                    case Order<?> o -> sorts.addAll(o.sorts());
                    case null, default -> {
                        filterArgs.add(args[i]);
                        filterParams.add(parameters[i]);
                    }
                }
            }
        }

        // 1. deleteBy...
        if (!method.isAnnotationPresent(Find.class) && name.startsWith("deleteBy")) {
            CriteriaDelete delete = cb.createCriteriaDelete(entityType);
            Root root = delete.from(entityType);
            Predicate where = buildDerivedPredicate(cb, root, name.substring("deleteBy".length()), filterArgs,
                    new int[] { 0 });
            if (where != null)
                delete.where(where);
            int deleted = em.createQuery(delete).executeUpdate();
            return convertDeleteReturn(deleted, method.getReturnType());
        }

        // 2. countBy... ou existsBy...
        if (!method.isAnnotationPresent(Find.class) && (name.startsWith("countBy") || name.startsWith("existsBy"))) {
            String prefix = name.startsWith("countBy") ? "countBy" : "existsBy";
            CriteriaQuery<Long> cq = cb.createQuery(Long.class);
            Root root = cq.from(entityType);
            cq.select(cb.count(root));
            Predicate where = buildDerivedPredicate(cb, root, name.substring(prefix.length()), filterArgs,
                    new int[] { 0 });
            if (where != null)
                cq.where(where);
            long count = em.createQuery(cq).getSingleResult();
            return prefix.equals("existsBy") ? count > 0 : count;
        }

        // 3. @Find ou findBy... / findAllBy...
        CriteriaQuery cq = cb.createQuery(entityType);
        Root root = cq.from(entityType);
        cq.select(root);

        List<jakarta.persistence.criteria.Order> jpaOrders = new ArrayList<>();
        Predicate where;

        if (method.isAnnotationPresent(Find.class)) {
            where = buildParameterPredicate(cb, root, filterParams, filterArgs);
        } else {
            String spec = name.startsWith("findAllBy")
                    ? name.substring("findAllBy".length())
                    : name.substring("findBy".length());

            int orderIdx = spec.indexOf("OrderBy");
            String filterPart = orderIdx >= 0 ? spec.substring(0, orderIdx) : spec;
            String orderPart = orderIdx >= 0 ? spec.substring(orderIdx + "OrderBy".length()) : "";

            where = buildDerivedPredicate(cb, root, filterPart, filterArgs, new int[] { 0 });
            if (!orderPart.isEmpty()) {
                parseStaticOrderBy(cb, root, orderPart, jpaOrders);
            }
        }

        if (where != null)
            cq.where(where);

        // Adiciona ordenações dinâmicas vindas de Sort / Order
        for (Sort<?> s : sorts) {
            @SuppressWarnings("unchecked")
            Expression<?> expr = s.ignoreCase()
                    ? cb.lower((Expression<String>) resolvePath(root, s.property()))
                    : resolvePath(root, s.property());

            jpaOrders.add(s.isAscending() ? cb.asc(expr) : cb.desc(expr));
        }
        if (!jpaOrders.isEmpty()) {
            cq.orderBy(jpaOrders);
        }

        TypedQuery<?> query = em.createQuery(cq);

        // Paginação com PageRequest -> retorna SimplePage
        if (pageRequest != null || Page.class.isAssignableFrom(method.getReturnType())) {
            if (pageRequest == null)
                pageRequest = PageRequest.ofPage(1);
            query.setFirstResult((int) ((pageRequest.page() - 1) * pageRequest.size()));
            query.setMaxResults(pageRequest.size());
            List<?> content = query.getResultList();

            long total = -1L;
            if (pageRequest.requestTotal()) {
                CriteriaQuery<Long> countCq = cb.createQuery(Long.class);
                Root countRoot = countCq.from(entityType);
                countCq.select(cb.count(countRoot));
                Predicate countWhere = method.isAnnotationPresent(Find.class)
                        ? buildParameterPredicate(cb, countRoot, filterParams, filterArgs)
                        : buildDerivedPredicate(cb, countRoot, extractFilterSpec(name), filterArgs, new int[] { 0 });
                if (countWhere != null)
                    countCq.where(countWhere);
                total = em.createQuery(countCq).getSingleResult();
            }
            return new SimplePage<>(content, pageRequest, total);
        }

        if (limit != null) {
            query.setFirstResult((int) (limit.startAt() - 1));
            query.setMaxResults(limit.maxResults());
        }

        return formatReturn(query, method.getReturnType());
    }

    private static Predicate buildParameterPredicate(CriteriaBuilder cb, Root<?> root, List<Parameter> params,
            List<Object> args) {
        List<Predicate> predicates = new ArrayList<>();
        for (int i = 0; i < params.size(); i++) {
            By by = params.get(i).getAnnotation(By.class);
            String fieldName = (by != null && !by.value().isBlank()) ? by.value() : params.get(i).getName();
            Object val = args.get(i);
            predicates.add(val == null ? cb.isNull(resolvePath(root, fieldName))
                    : cb.equal(resolvePath(root, fieldName), val));
        }
        return predicates.isEmpty() ? null : cb.and(predicates.toArray(new Predicate[0]));
    }

    private static Predicate buildDerivedPredicate(CriteriaBuilder cb, Root<?> root, String filterSpec,
            List<Object> args, int[] argIdx) {
        if (filterSpec == null || filterSpec.isBlank())
            return null;

        String[] orGroups = filterSpec.split("Or");
        List<Predicate> orPredicates = new ArrayList<>();

        for (String orGroup : orGroups) {
            String[] andTerms = orGroup.split("And");
            List<Predicate> andPredicates = new ArrayList<>();
            for (String term : andTerms) {
                if (!term.isBlank()) {
                    andPredicates.add(parseCondition(cb, root, term, args, argIdx));
                }
            }
            if (!andPredicates.isEmpty()) {
                orPredicates.add(cb.and(andPredicates.toArray(new Predicate[0])));
            }
        }
        return orPredicates.isEmpty() ? null : cb.or(orPredicates.toArray(new Predicate[0]));
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static Predicate parseCondition(CriteriaBuilder cb, Root<?> root, String token, List<Object> args,
            int[] idx) {
        boolean ignoreCase = token.endsWith("IgnoreCase");
        if (ignoreCase)
            token = token.substring(0, token.length() - "IgnoreCase".length());

        String op = "Equals";
        String[] operators = {
                "GreaterThanEqual", "LessThanEqual", "GreaterThan", "LessThan",
                "Containing", "StartsWith", "EndsWith", "Like", "Between",
                "NotIn", "In", "IsNotNull", "NotNull", "IsNull", "Null",
                "True", "False", "Not"
        };
        for (String candidate : operators) {
            if (token.endsWith(candidate) && token.length() > candidate.length()) {
                op = candidate;
                token = token.substring(0, token.length() - candidate.length());
                break;
            }
        }

        String field = decapitalize(token);
        Path path = resolvePath(root, field);

        return switch (op) {
            case "IsNull", "Null" -> cb.isNull(path);
            case "IsNotNull", "NotNull" -> cb.isNotNull(path);
            case "True" -> cb.isTrue(path);
            case "False" -> cb.isFalse(path);
            case "Between" -> cb.between(path, (Comparable) args.get(idx[0]++), (Comparable) args.get(idx[0]++));
            case "In" -> path.in((Collection<?>) args.get(idx[0]++));
            case "NotIn" -> cb.not(path.in((Collection<?>) args.get(idx[0]++)));
            case "GreaterThan" -> cb.greaterThan(path, (Comparable) args.get(idx[0]++));
            case "GreaterThanEqual" -> cb.greaterThanOrEqualTo(path, (Comparable) args.get(idx[0]++));
            case "LessThan" -> cb.lessThan(path, (Comparable) args.get(idx[0]++));
            case "LessThanEqual" -> cb.lessThanOrEqualTo(path, (Comparable) args.get(idx[0]++));
            case "Like", "Containing", "StartsWith", "EndsWith" -> {
                String pattern = String.valueOf(args.get(idx[0]++));
                if (op.equals("Containing"))
                    pattern = "%" + pattern + "%";
                else if (op.equals("StartsWith"))
                    pattern = pattern + "%";
                else if (op.equals("EndsWith"))
                    pattern = "%" + pattern;
                yield ignoreCase
                        ? cb.like(cb.lower(path), pattern.toLowerCase())
                        : cb.like(path, pattern);
            }
            case "Not" -> {
                Object val = args.get(idx[0]++);
                yield ignoreCase && val instanceof String s
                        ? cb.notEqual(cb.lower(path), s.toLowerCase())
                        : cb.notEqual(path, val);
            }
            default -> {
                Object val = args.get(idx[0]++);
                if (val == null)
                    yield cb.isNull(path);
                yield ignoreCase && val instanceof String s
                        ? cb.equal(cb.lower(path), s.toLowerCase())
                        : cb.equal(path, val);
            }
        };
    }

    private static void parseStaticOrderBy(CriteriaBuilder cb, Root<?> root, String orderSpec,
            List<jakarta.persistence.criteria.Order> orders) {
        String remaining = orderSpec;
        while (!remaining.isEmpty()) {
            int ascIdx = remaining.indexOf("Asc");
            int descIdx = remaining.indexOf("Desc");

            if (ascIdx >= 0 && (descIdx < 0 || ascIdx < descIdx)) {
                String field = decapitalize(remaining.substring(0, ascIdx));
                orders.add(cb.asc(resolvePath(root, field)));
                remaining = remaining.substring(ascIdx + 3);
            } else if (descIdx >= 0) {
                String field = decapitalize(remaining.substring(0, descIdx));
                orders.add(cb.desc(resolvePath(root, field)));
                remaining = remaining.substring(descIdx + 4);
            } else {
                orders.add(cb.asc(resolvePath(root, decapitalize(remaining))));
                break;
            }
        }
    }

    private static Path<?> resolvePath(Root<?> root, String propertyPath) {
        Path<?> path = root;
        for (String part : propertyPath.split("\\.")) {
            path = path.get(part);
        }
        return path;
    }

    private static String extractFilterSpec(String methodName) {
        String spec = methodName.startsWith("findAllBy")
                ? methodName.substring("findAllBy".length())
                : methodName.substring("findBy".length());
        int orderIdx = spec.indexOf("OrderBy");
        return orderIdx >= 0 ? spec.substring(0, orderIdx) : spec;
    }

    private static String decapitalize(String str) {
        if (str == null || str.isEmpty())
            return str;
        return Character.toLowerCase(str.charAt(0)) + str.substring(1);
    }

    private static Object formatReturn(TypedQuery<?> query, Class<?> returnType) {
        if (Stream.class.isAssignableFrom(returnType))
            return query.getResultStream();
        if (List.class.isAssignableFrom(returnType) || Iterable.class.equals(returnType))
            return query.getResultList();
        if (Optional.class.isAssignableFrom(returnType)) {
            List<?> list = query.setMaxResults(1).getResultList();
            return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
        }
        List<?> list = query.setMaxResults(1).getResultList();
        return list.isEmpty() ? null : list.get(0);
    }

    private static Object convertDeleteReturn(int deleted, Class<?> returnType) {
        if (returnType == void.class || returnType == Void.class)
            return null;
        if (returnType == long.class || returnType == Long.class)
            return (long) deleted;
        if (returnType == boolean.class || returnType == Boolean.class)
            return deleted > 0;
        return deleted;
    }
}
