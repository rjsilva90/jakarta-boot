package io.github.jakartaboot.core.data;

import io.github.jakartaboot.api.JakartaBootException;
import jakarta.data.page.PageRequest;
import jakarta.data.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class SimplePageAndFactoryTest {

    static class Registro {
        @Id
        Long id;
        String valor;

        Registro(Long id, String valor) {
            this.id = id;
            this.valor = valor;
        }
    }

    interface RegistroRepo extends CrudRepository<Registro, Long> {
        @Insert
        Registro inserir(Registro r);

        @Update
        void atualizar(Registro r);

        @Save
        Registro salvar(Registro r);

        @Delete
        void apagar(Registro r);

        @Query("SELECT COUNT(r) FROM Registro r")
        long total();

        default String padrao() {
            return "ok";
        }
    }

    interface RepoSemGenerico {
    }

    @Test
    void deveValidarFactoryEMetodosPadrao() {
        assertThatThrownBy(
                () -> JakartaDataRepositoryProxyFactory.createProxy(RepoSemGenerico.class, mock(EntityManager.class)))
                .isInstanceOf(JakartaBootException.class);

        EntityManager em = mock(EntityManager.class);
        RegistroRepo repo = JakartaDataRepositoryProxyFactory.createProxy(RegistroRepo.class, em);
        assertThat(repo.padrao()).isEqualTo("ok");
        assertThat(repo.toString()).contains("Registro");
    }

    @Test
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void deveExecutarCicloDeVidaFindAllETotal() {
        EntityManager em = mock(EntityManager.class);
        Registro novo = new Registro(null, "A");
        Registro salvo = new Registro(5L, "B");
        when(em.merge(salvo)).thenReturn(salvo);
        when(em.contains(salvo)).thenReturn(true);

        RegistroRepo repo = JakartaDataRepositoryProxyFactory.createProxy(RegistroRepo.class, em);
        repo.inserir(novo);
        repo.atualizar(salvo);
        repo.salvar(novo);
        repo.apagar(salvo);
        repo.saveAll(List.of(novo, salvo));
        repo.deleteAll(List.of(salvo));

        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery cq = mock(CriteriaQuery.class);
        Root root = mock(Root.class);
        TypedQuery<Registro> tq = mock(TypedQuery.class);
        when(em.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(Registro.class)).thenReturn(cq);
        when(cq.from(Registro.class)).thenReturn(root);
        when(em.createQuery(cq)).thenReturn(tq);
        when(tq.getResultStream()).thenAnswer(inv -> Stream.of(salvo));

        TypedQuery<Long> countQ = mock(TypedQuery.class);
        when(em.createQuery("SELECT COUNT(r) FROM Registro r", Long.class)).thenReturn(countQ);
        when(countQ.setMaxResults(1)).thenReturn(countQ);
        when(countQ.getResultList()).thenReturn(List.of(1L));

        assertThat(repo.findAll().toList()).containsExactly(salvo);
        assertThat(repo.total()).isEqualTo(1L);
    }

    @Test
    void deveValidarPaginacaoSimplePage() {
        SimplePage<String> p1 = new SimplePage<>(List.of("X", "Y"), PageRequest.ofPage(1, 2, true), 3L);
        assertThat(p1.hasContent()).isTrue();
        assertThat(p1.hasNext()).isTrue();
        assertThat(p1.hasPrevious()).isFalse();
        assertThat(p1.totalPages()).isEqualTo(2L);
        assertThat(p1.nextPageRequest().page()).isEqualTo(2L);
        assertThatThrownBy(p1::previousPageRequest).isInstanceOf(NoSuchElementException.class);

        SimplePage<String> p2 = new SimplePage<>(List.of("Z"), PageRequest.ofPage(2, 2, true), 3L);
        assertThat(p2.hasNext()).isFalse();
        assertThat(p2.hasPrevious()).isTrue();
        assertThat(p2.previousPageRequest().page()).isEqualTo(1L);
        assertThatThrownBy(p2::nextPageRequest).isInstanceOf(NoSuchElementException.class);

        SimplePage<String> semTotal = new SimplePage<>(List.of(), PageRequest.ofPage(1, 5, false), -1L);
        assertThat(semTotal.hasTotals()).isFalse();
        assertThatThrownBy(semTotal::totalElements).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(semTotal::totalPages).isInstanceOf(IllegalStateException.class);
    }

    static class RegistroFilho extends Registro {
        RegistroFilho(Long id, String valor) {
            super(id, valor);
        }
    }

    interface RegistroFilhoRepo extends CrudRepository<RegistroFilho, Long> {
        void metodoInexistente();
    }

    @Test
    @SuppressWarnings("unchecked")
    void deveCobrirHerancaDeleteAllSemArgsEMetodoNaoSuportado() {
        EntityManager em = mock(EntityManager.class);

        RegistroFilhoRepo repo = JakartaDataRepositoryProxyFactory.createProxy(RegistroFilhoRepo.class, em);
        RegistroFilho filho = new RegistroFilho(99L, "Heranca");
        when(em.merge(filho)).thenReturn(filho);

        repo.save(filho);
        repo.insertAll(List.of(filho));
        repo.updateAll(List.of(filho));

        assertThatThrownBy(repo::metodoInexistente).isInstanceOf(UnsupportedOperationException.class);
    }

}
