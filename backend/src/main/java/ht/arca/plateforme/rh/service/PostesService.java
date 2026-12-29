package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandePosteDepot;
import ht.arca.plateforme.rh.depot.EvenementCarriereDepot;
import ht.arca.plateforme.rh.depot.PostePrevuDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DemandePoste;
import ht.arca.plateforme.rh.domaine.EtatDemandePoste;
import ht.arca.plateforme.rh.domaine.EvenementCarriere;
import ht.arca.plateforme.rh.domaine.IntitulePoste;
import ht.arca.plateforme.rh.domaine.PostePrevu;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.Perimetre;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Postes prévus, occupés et vacants (Orelus, 29 déc. 2026 ; décret du 17 mai 2005, art. 34, 87 et 88).
 *
 * <p>Seuls les postes prévus sont enregistrés. Les postes occupés se comptent dans les dossiers : un départ, une mutation
 * ou un nouveau dossier change donc le tableau sans rien saisir de plus. Un agent en détachement ou en disponibilité
 * n'occupe plus son poste : au retour, il n'est réintégré que si un emploi est vacant (art. 132 et 143).
 */
@Service
public class PostesService {

    private static final int INTITULES_MAX = 10;

    private final PostePrevuDepot postes;
    private final DemandePosteDepot demandes;
    private final AgentDepot agents;
    private final EvenementCarriereDepot evenements;
    private final EcheancesRhService echeances;
    private final DirectionDepot directions;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;
    private final JdbcClient jdbc;
    private final Clock horloge;

    public PostesService(PostePrevuDepot postes, DemandePosteDepot demandes, AgentDepot agents,
                         EvenementCarriereDepot evenements, EcheancesRhService echeances, DirectionDepot directions,
                         CloisonnementService cloisonnement, JournalAudit audit, JdbcClient jdbc, Clock horloge) {
        this.postes = postes;
        this.demandes = demandes;
        this.agents = agents;
        this.evenements = evenements;
        this.echeances = echeances;
        this.directions = directions;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    /** Pourquoi une place se libérera : départ ouvert au dossier, ou retraite proche. */
    public enum Liberation { DEPART, RETRAITE }

    /** Agent en poste ; {@code libreLe} est vide si rien n'annonce son départ. */
    public record Occupant(Agent agent, LocalDate libreLe, Liberation raison) {
    }

    /**
     * Une ligne du tableau. {@code poste} est vide pour un poste inscrit dans des dossiers sans être prévu.
     * {@code bientotLibres} : places vacantes en plus une fois partis les agents annoncés.
     */
    public record Ligne(PostePrevu poste, Long directionId, String intitule, int prevus, int vacants, int bientotLibres,
                        int demandes, List<Occupant> occupants) {
        public int occupes() {
            return occupants.size();
        }
    }

    /** {@code sansPoste} : agents en activité dont le dossier n'indique aucun poste. */
    public record Tableau(List<Ligne> lignes, List<Agent> sansPoste) {
    }

    public record Saisie(Long directionId, String intitule, List<String> autresIntitules, String categorie,
                         String profil, Integer nombre) {
    }

    // Lecture -------------------------------------------------------------------------------------

    /** Le tableau des entités que la personne connectée peut consulter. */
    @Transactional(readOnly = true)
    public Tableau tableau() {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.POSTE_CONSULTER);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Tableau réservé à la RH, aux responsables et à la Direction générale.");
        }
        Tableau tout = calculer();
        return new Tableau(tout.lignes().stream().filter(l -> p.couvre(l.directionId())).toList(),
                tout.sansPoste().stream().filter(a -> p.couvre(a.getDirectionId())).toList());
    }

    /** Postes vacants de toute l'ARCA, ouverts à tout le personnel (art. 34). */
    @Transactional(readOnly = true)
    public List<Ligne> vacants() {
        return calculer().lignes().stream().filter(l -> l.vacants() > 0).toList();
    }

    /** Toutes les lignes, sans contrôle de droits. */
    Tableau calculer() {
        LocalDate jour = LocalDate.now(horloge);
        List<PostePrevu> prevus = postes.findAll();
        Map<IntituleCle, PostePrevu> parCle = new HashMap<>();
        prevus.forEach(p -> p.getIntitules().forEach(i -> parCle.put(new IntituleCle(p.getDirectionId(), i.cle()), p)));

        Map<Long, List<Occupant>> occupants = new HashMap<>();
        Map<IntituleCle, List<Occupant>> horsTableau = new LinkedHashMap<>();
        List<Agent> sansPoste = new ArrayList<>();
        for (Occupant o : enPoste(jour)) {
            IntituleCle cle = new IntituleCle(o.agent().getDirectionId(), IntitulePoste.cle(o.agent().getPoste()));
            if (cle.cle().isEmpty()) {
                sansPoste.add(o.agent());
            } else if (parCle.containsKey(cle)) {
                occupants.computeIfAbsent(parCle.get(cle).getId(), k -> new ArrayList<>()).add(o);
            } else {
                horsTableau.computeIfAbsent(cle, k -> new ArrayList<>()).add(o);
            }
        }
        Map<Long, Integer> enCours = demandes.findByEtatIn(EtatDemandePoste.OUVERTES).stream()
                .filter(d -> d.getPostePrevuId() != null)
                .collect(Collectors.toMap(DemandePoste::getPostePrevuId, d -> 1, Integer::sum));
        Map<Long, Boolean> actives = directions.findAll().stream()
                .collect(Collectors.toMap(Direction::getId, Direction::isActif));

        List<Ligne> lignes = new ArrayList<>();
        for (PostePrevu p : prevus) {
            List<Occupant> o = occupants.getOrDefault(p.getId(), List.of());
            // Les postes vides d'une entité retirée de l'organigramme ne sont plus à pourvoir.
            if (!o.isEmpty() || actives.getOrDefault(p.getDirectionId(), false)) {
                int vacants = Math.max(0, p.getNombre() - o.size());
                int restants = (int) o.stream().filter(x -> x.libreLe() == null).count();
                lignes.add(new Ligne(p, p.getDirectionId(), p.getIntitule(), p.getNombre(), vacants,
                        Math.max(0, p.getNombre() - restants) - vacants, enCours.getOrDefault(p.getId(), 0), o));
            }
        }
        horsTableau.forEach((cle, o) -> lignes.add(new Ligne(null, cle.directionId(), o.getFirst().agent().getPoste().trim(),
                0, 0, 0, 0, o)));
        lignes.sort(Comparator.comparing(Ligne::intitule, String.CASE_INSENSITIVE_ORDER));
        return new Tableau(lignes, sansPoste);
    }

    private record IntituleCle(Long directionId, String cle) {
    }

    /** Agents à leur poste ce jour, avec la date de leur départ si elle est annoncée. */
    private List<Occupant> enPoste(LocalDate jour) {
        List<Agent> presents = agents.enActivite(true, List.of(-1L)).stream()
                .filter(a -> a.getDateDepart() == null || !a.getDateDepart().isBefore(jour)).toList();
        if (presents.isEmpty()) {
            return List.of();
        }
        Map<Long, List<EvenementCarriere>> carrieres = evenements.findByAgentIdIn(presents.stream().map(Agent::getId).toList())
                .stream().collect(Collectors.groupingBy(EvenementCarriere::getAgentId));
        Map<Long, LocalDate> retraites = echeances.aSuivre(presents, jour).stream()
                .filter(e -> e.nature() == EcheancesRhService.Nature.RETRAITE)
                .collect(Collectors.toMap(e -> e.agent().getId(), EcheancesRhService.Echeance::date));
        return presents.stream()
                .filter(a -> ReglesCarriere.positionAu(carrieres.getOrDefault(a.getId(), List.of()), jour).isEmpty())
                .map(a -> a.getDateDepart() != null ? new Occupant(a, a.getDateDepart(), Liberation.DEPART)
                        : retraites.containsKey(a.getId())
                                ? new Occupant(a, retraites.get(a.getId()), Liberation.RETRAITE)
                                : new Occupant(a, null, null))
                .toList();
    }

    /** La ligne d'un poste prévu ; vide si son entité a été retirée et que personne ne l'occupe. */
    java.util.Optional<Ligne> ligne(Long posteId) {
        return calculer().lignes().stream().filter(l -> l.poste() != null && l.poste().getId().equals(posteId)).findFirst();
    }

    /**
     * Places que l'on peut encore demander de pourvoir : vacantes ou bientôt libres, moins celles que visent déjà
     * d'autres demandes. Une création ne compte qu'une fois accordée, quand ses places sont au tableau.
     */
    int disponibles(Long posteId, Long saufDemandeId) {
        int visees = demandes.findByPostePrevuId(posteId).stream()
                .filter(d -> !d.getId().equals(saufDemandeId) && EtatDemandePoste.OUVERTES.contains(d.getEtat()))
                .mapToInt(DemandePoste::restant).sum();
        return ligne(posteId).map(l -> l.vacants() + l.bientotLibres() - visees).orElse(0);
    }

    // Tenue du tableau par la RH --------------------------------------------------------------------

    /** Ajoute un poste prévu. */
    @Transactional
    public PostePrevu creer(Saisie s) {
        exigerGestion(s.directionId());
        Direction d = directions.findById(s.directionId()).filter(Direction::isActif)
                .filter(x -> x.getType().accueilleDesComptes())
                .orElseThrow(() -> new ErreurMetier("DIRECTION_INCONNUE", "Entité inconnue ou retirée."));
        PostePrevu p = new PostePrevu(d.getId());
        remplir(p, s);
        postes.saveAndFlush(p);
        // Une place ajoutée par la RH n'est pas un poste qui se libère : pas d'avis le lendemain.
        decalerSignales(p.getId(), vacants(p.getId()));
        tracer(ActionAudit.CREATION, "Poste prévu ajouté : ", p);
        return p;
    }

    /** Corrige un poste prévu ; son entité ne change pas. */
    @Transactional
    public PostePrevu modifier(Long id, Saisie s, Integer version) {
        PostePrevu p = gerable(id);
        Textes.verifierVersion(PostePrevu.class, p.getVersion(), version);
        int avant = vacants(id);
        remplir(p, s);
        postes.flush();
        decalerSignales(id, vacants(id) - avant);
        tracer(ActionAudit.MODIFICATION, "Poste prévu modifié : ", p);
        return p;
    }

    /** Retire un poste du tableau ; les dossiers des agents ne changent pas. */
    @Transactional
    public void supprimer(Long id) {
        PostePrevu p = gerable(id);
        if (demandes.existsByPostePrevuIdAndEtatIn(id, EtatDemandePoste.OUVERTES)) {
            throw new ErreurMetier("DEMANDE_EN_COURS", "Une demande est en cours sur ce poste : il ne peut pas être retiré.");
        }
        postes.delete(p);
        tracer(ActionAudit.ANNULATION, "Poste prévu retiré : ", p);
    }

    /** Ajoute au tableau tous les postes inscrits dans les dossiers et pas encore prévus, avec leurs occupants actuels. */
    @Transactional
    public int reprendre() {
        List<Ligne> absentes = tableau().lignes().stream().filter(l -> l.poste() == null)
                .filter(l -> cloisonnement.perimetre(PermissionsRh.POSTE_GERER).couvre(l.directionId())).toList();
        absentes.forEach(l -> creer(new Saisie(l.directionId(), l.intitule(), null, null, null, l.occupes())));
        return absentes.size();
    }

    /** Ajoute ou enlève des places à la suite d'une décision de la Direction générale. */
    void ajuster(PostePrevu p, int places) {
        int avant = vacants(p.getId());
        p.setNombre(Math.max(0, p.getNombre() + places));
        postes.flush();
        decalerSignales(p.getId(), vacants(p.getId()) - avant);
    }

    /** Le poste de cette entité qui porte cet intitulé, ou un nouveau sans aucune place. */
    PostePrevu trouverOuCreer(Long directionId, String intitule, String profil) {
        String cle = IntitulePoste.cle(intitule);
        return postes.findByDirectionId(directionId).stream()
                .filter(p -> p.getIntitules().stream().anyMatch(i -> i.cle().equals(cle))).findFirst()
                .orElseGet(() -> {
                    PostePrevu p = new PostePrevu(directionId);
                    remplir(p, new Saisie(directionId, intitule, null, null, profil, 0));
                    return postes.saveAndFlush(p);
                });
    }

    private int vacants(Long id) {
        return ligne(id).map(Ligne::vacants).orElse(0);
    }

    private void decalerSignales(Long id, int ecart) {
        jdbc.sql("UPDATE rh.poste_prevu SET vacants_signales = greatest(0, vacants_signales + ?) WHERE id = ?")
                .params(ecart, id).update();
    }

    /** Contrôle la saisie et la reporte sur le poste. */
    private void remplir(PostePrevu p, Saisie s) {
        String officiel = intitule(s.intitule());
        if (s.nombre() == null || s.nombre() < 0 || s.nombre() > 999) {
            throw new ErreurMetier("NOMBRE_INVALIDE", "Nombre de places prévues : de 0 à 999.");
        }
        String categorie = Textes.nettoyer(s.categorie());
        if (categorie != null && !List.of("A", "B", "C", "D").contains(categorie)) {
            throw new ErreurMetier("CATEGORIE_INVALIDE", "Catégorie d'emploi : A, B, C ou D.");
        }
        Map<String, IntitulePoste> tous = new LinkedHashMap<>();
        tous.put(IntitulePoste.cle(officiel), IntitulePoste.de(p.getDirectionId(), officiel));
        for (String autre : s.autresIntitules() == null ? List.<String>of() : s.autresIntitules()) {
            if (Textes.nettoyer(autre) != null) {
                tous.putIfAbsent(IntitulePoste.cle(intitule(autre)), IntitulePoste.de(p.getDirectionId(), autre));
            }
        }
        // Un poste renommé garde ses occupants : l'ancien intitulé reste reconnu dans les dossiers.
        if (p.getIntitule() != null) {
            tous.putIfAbsent(IntitulePoste.cle(p.getIntitule()), IntitulePoste.de(p.getDirectionId(), p.getIntitule()));
        }
        if (tous.size() > INTITULES_MAX) {
            throw new ErreurMetier("TROP_D_INTITULES", "Un poste garde " + INTITULES_MAX + " intitulés au plus.");
        }
        postes.findByDirectionId(p.getDirectionId()).stream().filter(x -> !x.getId().equals(p.getId()))
                .flatMap(x -> x.getIntitules().stream()).filter(i -> tous.containsKey(i.cle())).findFirst()
                .ifPresent(i -> {
                    throw new ErreurMetier("POSTE_EXISTANT",
                            "« " + i.intitule() + " » est déjà un poste prévu de cette entité.");
                });
        p.nommer(officiel, List.copyOf(tous.values()));
        p.setNombre(s.nombre());
        p.setCategorie(categorie);
        p.setProfil(texte(s.profil(), "Profil", 1000));
    }

    /** Intitulé nettoyé, avec au moins une lettre ou un chiffre. */
    static String intitule(String saisi) {
        String t = Textes.nettoyer(saisi);
        if (t == null || t.length() > 150 || IntitulePoste.cle(t).isEmpty()) {
            throw new ErreurMetier("INTITULE_INVALIDE", "Indiquez l'intitulé du poste, en 150 caractères au plus.");
        }
        return t;
    }

    static String texte(String saisi, String libelle, int max) {
        String t = Textes.nettoyer(saisi);
        if (t != null && t.length() > max) {
            throw new ErreurMetier("TEXTE_TROP_LONG", libelle + " : " + max + " caractères au plus.");
        }
        return t;
    }

    private PostePrevu gerable(Long id) {
        PostePrevu p = postes.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Poste introuvable."));
        exigerGestion(p.getDirectionId());
        return p;
    }

    private void exigerGestion(Long directionId) {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.POSTE_GERER);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Le tableau des postes est tenu par le DRH et les chefs de service RH.");
        }
        if (!p.couvre(directionId)) {
            throw ErreurMetier.introuvable("Entité introuvable.");
        }
    }

    private void tracer(ActionAudit action, String resume, PostePrevu p) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + p.getIntitule())
                .entite("poste_prevu", p.getId())
                .apres(Map.of("direction_id", p.getDirectionId(), "nombre", p.getNombre()))
                .construire());
    }
}
