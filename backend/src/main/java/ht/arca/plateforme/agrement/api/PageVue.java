package ht.arca.plateforme.agrement.api;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/** Une page de résultats. */
public record PageVue<T>(List<T> elements, long total, int page, int pages) {

    static <E, T> PageVue<T> de(Page<E> p, Function<E, T> conversion) {
        return new PageVue<>(p.map(conversion).getContent(), p.getTotalElements(), p.getNumber(), p.getTotalPages());
    }

    static PageRequest requete(int page, int taille, Sort tri) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(taille, 1), 100), tri);
    }
}
