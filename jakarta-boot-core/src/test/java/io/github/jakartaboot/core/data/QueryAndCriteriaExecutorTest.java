package io.github.jakartaboot.core.data;

import jakarta.data.Limit;
import jakarta.data.Order;
import jakarta.data.Sort;
import jakarta.data.page.Page;
import jakarta.data.page.PageRequest;
import jakarta.data.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SuppressWarnings({ "unchecked", "rawtypes" })
class QueryAndCriteriaExecutorTest {

    static class Tarefa {
        @Id
        Long id;
        String titulo;
        String status;
        boolean ativa;
    }

    interface TarefaRepo extends CrudRepository<Tarefa, Long> {
        @Query("SELECT t FROM Tarefa t WHERE t.status = :status")
        List<Tarefa> porStatus(@Param("status") String status, Limit limit);

        @Query("WHERE status = :status")
        Page<Tarefa> paginado(@Param("status") String status, PageRequest pr, Order<Tarefa> order);

        @Query("UPDATE Tarefa t SET t.status = :novo WHERE t.id = :id")
        int atualizarStatus(@Param("novo") String novo, @Param("id") Long id);

        @Find
        Optional<Tarefa> buscarPorTitulo(@By("titulo") String titulo);

        List<Tarefa> findByTituloContainingIgnoreCaseAndAtivaTrueOrStatusNotOrderByTituloAscIdDesc(String titulo,
                String status);

        long countByStatusInAndIdBetween(List<String> status, Long min, Long max);

        boolean existsByTituloIsNull();

        int deleteByStatus(String status);

        @Query("FROM Tarefa t WHERE t.titulo = ?1")
        Stream<Tarefa> streamPorTituloPosicional(String titulo);

        @Query("DELETE FROM Tarefa t WHERE t.status = :status")
        boolean apagarPorStatusBool(@Param("status") String status);

        List<Tarefa> findByTituloStartsWithAndTituloEndsWithAndIdGreaterThanAndIdLessThan(
                String prefix, String suffix, Long min, Long max);

        List<Tarefa> findByIdGreaterThanEqualAndIdLessThanEqualAndStatusNotInAndTituloIsNotNullAndAtivaFalse(
                Long min, Long max, List<String> excluidos);

        @Find
        Tarefa buscarUnico(@By("titulo") String titulo);

        Optional<Tarefa> findByStatus(String status);

    }

    @Test
    void deveExecutarQueriesJpqlJdqlEPaginacao() {
        EntityManager em = mock(EntityManager.class);
        TypedQuery<Tarefa> tq = mock(TypedQuery.class);
        TypedQuery<Long> countQ = mock(TypedQuery.class);
        jakarta.persistence.Query rawQ = mock(jakarta.persistence.Query.class);

        when(em.createQuery(anyString(), eq(Tarefa.class))).thenReturn(tq);
        when(em.createQuery(contains("COUNT(*)"), eq(Long.class))).thenReturn(countQ);
        when(em.createQuery(startsWith("UPDATE "))).thenReturn(rawQ);
        when(tq.setParameter(anyString(), any())).thenReturn(tq);
        when(countQ.setParameter(anyString(), any())).thenReturn(countQ);
        when(rawQ.setParameter(anyString(), any())).thenReturn(rawQ);
        when(tq.getResultList()).thenReturn(List.of(new Tarefa()));
        when(countQ.getSingleResult()).thenReturn(1L);
        when(rawQ.executeUpdate()).thenReturn(1);

        TarefaRepo repo = JakartaDataRepositoryProxyFactory.createProxy(TarefaRepo.class, em);

        assertThat(repo.porStatus("PENDENTE", Limit.of(5))).hasSize(1);
        verify(tq).setMaxResults(5);

        Page<Tarefa> page = repo.paginado("PENDENTE", PageRequest.ofPage(1, 10, true), Order.by(Sort.asc("titulo")));
        assertThat(page.content()).hasSize(1);
        assertThat(page.totalElements()).isEqualTo(1L);

        assertThat(repo.atualizarStatus("CONCLUIDA", 1L)).isEqualTo(1);
    }

    @Test
    void deveExecutarFindEDerivacoesViaCriteria() {
        EntityManager em = mock(EntityManager.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery cq = mock(CriteriaQuery.class);
        CriteriaDelete cd = mock(CriteriaDelete.class);
        Root root = mock(Root.class);
        Path path = mock(Path.class);
        Predicate pred = mock(Predicate.class);
        TypedQuery tq = mock(TypedQuery.class);
        jakarta.persistence.Query rawQ = mock(jakarta.persistence.Query.class);

        when(em.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(Tarefa.class)).thenReturn(cq);
        when(cb.createQuery(Long.class)).thenReturn(cq);
        when(cb.createCriteriaDelete(Tarefa.class)).thenReturn(cd);
        when(cq.from(Tarefa.class)).thenReturn(root);
        when(cd.from(Tarefa.class)).thenReturn(root);
        when(root.get(anyString())).thenReturn(path);
        when(cb.lower(any())).thenReturn(path);
        when(cb.equal(any(), any())).thenReturn(pred);
        when(cb.notEqual(any(), any())).thenReturn(pred);
        when(cb.like(any(Expression.class), anyString())).thenReturn(pred);
        when(cb.isTrue(any())).thenReturn(pred);
        when(cb.isNull(any())).thenReturn(pred);
        when(path.in(anyCollection())).thenReturn(pred);
        when(cb.between(any(), any(Comparable.class), any(Comparable.class))).thenReturn(pred);
        when(cb.and(any(Predicate[].class))).thenReturn(pred);
        when(cb.or(any(Predicate[].class))).thenReturn(pred);
        when(em.createQuery(cq)).thenReturn(tq);
        when(em.createQuery(cd)).thenReturn(rawQ);
        when(tq.setMaxResults(1)).thenReturn(tq);
        when(tq.getResultList()).thenReturn(List.of(new Tarefa()));
        when(tq.getSingleResult()).thenReturn(2L);
        when(rawQ.executeUpdate()).thenReturn(3);

        TarefaRepo repo = JakartaDataRepositoryProxyFactory.createProxy(TarefaRepo.class, em);

        assertThat(repo.buscarPorTitulo("Teste")).isPresent();
        assertThat(repo.findByTituloContainingIgnoreCaseAndAtivaTrueOrStatusNotOrderByTituloAscIdDesc("a", "X"))
                .hasSize(1);
        assertThat(repo.countByStatusInAndIdBetween(List.of("A"), 1L, 10L)).isEqualTo(2L);
        assertThat(repo.existsByTituloIsNull()).isTrue();
        assertThat(repo.deleteByStatus("ANTIGA")).isEqualTo(3);
        assertThat(repo.buscarUnico(null)).isNotNull();
        assertThat(repo.findByStatus("PENDENTE")).isPresent();
        assertThat(repo.findAll(PageRequest.ofPage(1, 5, false), Order.by(Sort.desc("titulo"))).content()).hasSize(1);

    }

    @Test
    void deveCobrirOperadoresExtrasCriteriaEStreamJpql() {
        EntityManager em = mock(EntityManager.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery cq = mock(CriteriaQuery.class);
        Root root = mock(Root.class);
        Path path = mock(Path.class);
        Predicate pred = mock(Predicate.class);
        TypedQuery tq = mock(TypedQuery.class);
        jakarta.persistence.Query rawQ = mock(jakarta.persistence.Query.class);

        when(em.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(Tarefa.class)).thenReturn(cq);
        when(cq.from(Tarefa.class)).thenReturn(root);
        when(root.get(anyString())).thenReturn(path);
        when(cb.like(any(Expression.class), anyString())).thenReturn(pred);
        when(cb.greaterThan(any(), any(Comparable.class))).thenReturn(pred);
        when(cb.lessThan(any(), any(Comparable.class))).thenReturn(pred);
        when(cb.greaterThanOrEqualTo(any(), any(Comparable.class))).thenReturn(pred);
        when(cb.lessThanOrEqualTo(any(), any(Comparable.class))).thenReturn(pred);
        when(path.in(anyCollection())).thenReturn(pred);
        when(cb.not(any())).thenReturn(pred);
        when(cb.isNotNull(any())).thenReturn(pred);
        when(cb.isFalse(any())).thenReturn(pred);
        when(cb.and(any(Predicate[].class))).thenReturn(pred);
        when(cb.or(any(Predicate[].class))).thenReturn(pred);
        when(em.createQuery(cq)).thenReturn(tq);
        when(tq.getResultList()).thenReturn(List.of(new Tarefa()));

        // @Query com FROM e parâmetro posicional ?1 + Stream
        when(em.createQuery(startsWith("SELECT e FROM Tarefa"), eq(Tarefa.class))).thenReturn(tq);
        when(tq.setParameter(eq(1), any())).thenReturn(tq);
        when(tq.getResultStream()).thenAnswer(inv -> java.util.stream.Stream.of(new Tarefa()));

        // Bulk DELETE retornando boolean
        when(em.createQuery(startsWith("DELETE FROM"))).thenReturn(rawQ);
        when(rawQ.setParameter(anyString(), any())).thenReturn(rawQ);
        when(rawQ.executeUpdate()).thenReturn(2);

        TarefaRepo repo = JakartaDataRepositoryProxyFactory.createProxy(TarefaRepo.class, em);

        assertThat(repo.findByTituloStartsWithAndTituloEndsWithAndIdGreaterThanAndIdLessThan("A", "Z", 1L, 10L))
                .hasSize(1);
        assertThat(repo.findByIdGreaterThanEqualAndIdLessThanEqualAndStatusNotInAndTituloIsNotNullAndAtivaFalse(1L, 10L,
                List.of("X"))).hasSize(1);
        assertThat(repo.streamPorTituloPosicional("Teste").toList()).hasSize(1);
        assertThat(repo.apagarPorStatusBool("LIXO")).isTrue();
    }

}
