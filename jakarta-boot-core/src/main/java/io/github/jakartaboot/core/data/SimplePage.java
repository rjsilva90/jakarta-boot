package io.github.jakartaboot.core.data;

import jakarta.data.page.Page;
import jakarta.data.page.PageRequest;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * Implementação nativa e leve de {@link Page} do Jakarta Data 1.0.
 */
public final class SimplePage<T> implements Page<T> {

    private final List<T> content;
    private final PageRequest pageRequest;
    private final long totalElements;

    public SimplePage(List<T> content, PageRequest pageRequest, long totalElements) {
        this.content = content != null ? Collections.unmodifiableList(content) : List.of();
        this.pageRequest = pageRequest;
        this.totalElements = totalElements;
    }

    @Override
    public List<T> content() {
        return content;
    }

    @Override
    public boolean hasContent() {
        return !content.isEmpty();
    }

    @Override
    public int numberOfElements() {
        return content.size();
    }

    @Override
    public boolean hasNext() {
        return pageRequest.page() < totalPages();
    }

    @Override
    public boolean hasPrevious() {
        return pageRequest.page() > 1;
    }

    @Override
    public PageRequest pageRequest() {
        return pageRequest;
    }

    @Override
    public PageRequest nextPageRequest() {
        if (!hasNext()) {
            throw new java.util.NoSuchElementException("Não há próxima página disponível.");
        }
        return PageRequest.ofPage(pageRequest.page() + 1, pageRequest.size(), pageRequest.requestTotal());
    }

    @Override
    public PageRequest previousPageRequest() {
        if (!hasPrevious()) {
            throw new java.util.NoSuchElementException("Não há página anterior disponível.");
        }
        return PageRequest.ofPage(pageRequest.page() - 1, pageRequest.size(), pageRequest.requestTotal());
    }

    @Override
    public boolean hasTotals() {
        return totalElements >= 0;
    }

    @Override
    public long totalElements() {
        if (!hasTotals()) {
            throw new IllegalStateException("Total de elementos não foi solicitado no PageRequest.");
        }
        return totalElements;
    }

    @Override
    public long totalPages() {
        if (!hasTotals()) {
            throw new IllegalStateException("Total de páginas não foi solicitado no PageRequest.");
        }
        if (pageRequest.size() <= 0) {
            return 0;
        }
        return (totalElements + pageRequest.size() - 1) / pageRequest.size();
    }

    @Override
    public Iterator<T> iterator() {
        return content.iterator();
    }
}
