package io.github.jakartaboot.core.data;

import jakarta.data.repository.CrudRepository;
import jakarta.data.repository.Query;
import jakarta.data.repository.Repository;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class JakartaDataRepositoryProxyTest {

    @Entity
    static class ItemTeste {
        @Id
        Long id;
        String nome;
    }

    @Repository
    interface ItemTesteRepository extends CrudRepository<ItemTeste, Long> {
        List<ItemTeste> findByNome(String nome);

        @Query("SELECT COUNT(e) FROM ItemTeste e")
        long count();

    }

    @Test
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void deveExecutarOperacoesCrudEQueryMethodsNoProxy() {
        EntityManager em = mock(EntityManager.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery cq = mock(CriteriaQuery.class);
        Root root = mock(Root.class);
        Path path = mock(Path.class);
        Predicate pred = mock(Predicate.class);
        TypedQuery query = mock(TypedQuery.class);

        when(em.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(any(Class.class))).thenReturn(cq);
        when(cq.from(any(Class.class))).thenReturn(root);
        when(em.createQuery(cq)).thenReturn(query);        
        when(root.get(anyString())).thenReturn(path);
        when(cb.equal(any(), any())).thenReturn(pred);
        when(cb.and(any(Predicate[].class))).thenReturn(pred);
        when(cb.or(any(Predicate[].class))).thenReturn(pred);

        var entity = new ItemTeste();
        when(query.getResultList()).thenReturn(List.of(entity));
        when(query.setMaxResults(1)).thenReturn(query);
        when(query.getResultStream()).thenAnswer(inv -> Stream.of(entity));

        when(em.find(any(), eq(1L))).thenReturn(entity);

        var repo = JakartaDataRepositoryProxyFactory.createProxy(ItemTesteRepository.class, em);
        repo.save(entity);
        verify(em).persist(entity);
        assertThat(repo.findAll().toList()).containsExactly(entity);
        assertThat(repo.findByNome("abc")).containsExactly(entity);
        assertThat(repo.findById(1L)).contains(entity);

    }

    @Test
    @SuppressWarnings("unchecked")
    void deveExecutarUpdateDeleteECountNoProxy() {
        EntityManager em = mock(EntityManager.class);
        TypedQuery<Long> countQuery = mock(TypedQuery.class);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(countQuery);
        when(countQuery.setMaxResults(1)).thenReturn(countQuery);
        when(countQuery.getResultList()).thenReturn(List.of(5L));

        ItemTeste existente = new ItemTeste();
        existente.id = 10L;
        existente.nome = "Mouse";

        when(em.contains(existente)).thenReturn(true);
        when(em.find(ItemTeste.class, 10L)).thenReturn(existente);

        ItemTesteRepository repo = JakartaDataRepositoryProxyFactory.createProxy(ItemTesteRepository.class, em);

        // Update (merge quando id != null)
        repo.save(existente);
        verify(em).merge(existente);

        // Count
        assertThat(repo.count()).isEqualTo(5L);

        // Delete & DeleteById
        repo.delete(existente);
        repo.deleteById(10L);
        verify(em, times(2)).remove(existente);
    }

    @Test
    void deveCobrirMetodosObjectEEntidadeDetachedNoProxy() {
        EntityManager em = mock(EntityManager.class);
        ItemTeste detached = new ItemTeste();
        detached.id = 99L;

        when(em.contains(detached)).thenReturn(false);
        when(em.merge(detached)).thenReturn(detached);

        ItemTesteRepository repo = JakartaDataRepositoryProxyFactory.createProxy(ItemTesteRepository.class, em);

        // Metodos de Object
        assertThat(repo.toString()).contains("JakartaBootRepositoryProxy[ItemTeste]");
        assertThat(repo.hashCode()).isNotZero();
        assertThat(repo.equals(repo)).isTrue();
        assertThat(repo.equals("outro")).isFalse();

        // Delete de entidade detached (chama em.merge antes de em.remove)
        repo.delete(detached);
        verify(em).merge(detached);
        verify(em).remove(detached);
    }

}
