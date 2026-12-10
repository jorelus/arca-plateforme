package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.ParametresAgrement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParametresAgrementDepot extends JpaRepository<ParametresAgrement, Short> {
}
