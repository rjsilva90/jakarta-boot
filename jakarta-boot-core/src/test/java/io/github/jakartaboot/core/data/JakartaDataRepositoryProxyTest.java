package io.github.jakartaboot.core.data;

import jakarta.data.repository.CrudRepository;
import jakarta.data.repository.Repository;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;
import jakarta.persistence.TypedQuery;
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
        long count();
    }

    @Test
    @SuppressWarnings("unchecked")
    void deveExecutarOperacoesCrudEQueryMethodsNoProxy() {
        EntityManager em = mock(EntityManager.class);
        TypedQuery<ItemTeste> query = mock(TypedQuery.class);
        when(em.createQuery(anyString(), eq(ItemTeste.class))).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);

        ItemTeste item = new ItemTeste();
        item.nome = "Teclado";
        when(query.getResultList()).thenReturn(List.of(item));

        ItemTesteRepository repo = JakartaDataRepositoryProxyFactory.createProxy(ItemTesteRepository.class, em);

        // Save novo (persist)
        repo.save(item);
        verify(em).persist(item);

        // findAll (Stream)
        Stream<ItemTeste> all = repo.findAll();
        assertThat(all.toList()).containsExactly(item);

        // Query method findByNome
        List<ItemTeste> porNome = repo.findByNome("Teclado");
        assertThat(porNome).containsExactly(item);

        // findById
        when(em.find(ItemTeste.class, 1L)).thenReturn(item);
        assertThat(repo.findById(1L)).contains(item);
    }

        @Test
    @SuppressWarnings("unchecked")
    void deveExecutarUpdateDeleteECountNoProxy() {
        EntityManager em = mock(EntityManager.class);
        TypedQuery<Long> countQuery = mock(TypedQuery.class);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(countQuery);
        when(countQuery.getSingleResult()).thenReturn(5L);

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
