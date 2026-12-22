package ht.arca.plateforme.vehicules.api;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** Une page de résultats. */
public record PageVue<T>(List<T> elements, long total, int page, int pages) {

    static <E, T> PageVue<T> de(Page<E> p, Function<E, T> conversion) {
        return new PageVue<>(p.map(conversion).getContent(), p.getTotalElements(), p.getNumber(), p.getTotalPages());
    }

    static org.springframework.data.domain.PageRequest requete(int page, int taille,
                                                               org.springframework.data.domain.Sort tri) {
        return org.springframework.data.domain.PageRequest.of(Math.max(page, 0), Math.min(Math.max(taille, 1), 100), tri);
    }
}
