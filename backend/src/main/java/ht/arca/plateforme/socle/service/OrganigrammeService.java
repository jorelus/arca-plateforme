package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Departement;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Organigramme saisi dans l'interface (D-07, SOC-06) : le Conseil d'administration à la racine
 * (D-55), puis la Direction générale ; directions et unités, de même rang ; services ; sections.
 * Une entité ne se supprime pas : elle est retirée avec une date de fin et reste en base (RG-06,
 * processus 4.3).
 */
@Service
public class OrganigrammeService {

    private final DirectionDepot directions;
    private final UtilisateurDepot utilisateurs;
    private final JournalAudit audit;
    private final DroitsService droits;
    private final PorteEntreeAgents porteEntree;

    public OrganigrammeService(DirectionDepot directions, UtilisateurDepot utilisateurs, JournalAudit audit,
                               DroitsService droits, PorteEntreeAgents porteEntree) {
        this.directions = directions;
        this.utilisateurs = utilisateurs;
        this.audit = audit;
        this.droits = droits;
        this.porteEntree = porteEntree;
    }

    public record Saisie(String code, String libelle, String sigle, TypeDirection type, Long parentId,
                         Long responsableId, LocalDate dateDebut, Departement departement, String localite,
                         Long adjointId) {
    }

    @Transactional(readOnly = true)
    public List<Direction> lister() {
        return directions.toutes();
    }

    /** Crée une entité, après contrôle du code et du niveau ; la Direction générale est unique. */
    @Transactional
    public Direction creer(Saisie s) {
        String code = normaliserCode(s.code());
        if (code == null) {
            // Code laissé vide : attribué automatiquement (demande d'Orelus, 15 déc. 2026).
            Direction parent = s.parentId() == null ? null : directions.findById(s.parentId()).orElse(null);
            code = genererCode(s.type(), s.libelle(), s.sigle(), parent);
        }
        if (directions.trouverParCode(code).isPresent()) {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        }
        if (s.type() == TypeDirection.DIRECTION_GENERALE) {
            throw new ErreurMetier("DG_UNIQUE", "La Direction générale existe déjà.");
        }
        if (s.type() == TypeDirection.CONSEIL_ADMINISTRATION) {
            throw new ErreurMetier("CA_UNIQUE",
                    "Le Conseil d'administration existe déjà : il est la racine de l'organigramme.");
        }
        Direction parent = parentValide(s.type(), s.parentId());
        Direction d = new Direction(code, s.libelle().trim(), s.type(), parent);
        d.setSigle(vide(s.sigle()));
        d.setDepartement(s.departement());
        d.setLocalite(vide(s.localite()));
        d.setResponsableId(responsableValide(s.type(), s.responsableId(), null));
        d.setAdjointId(adjointValide(s.type(), s.adjointId(), d.getResponsableId(), null));
        d.setDateDebut(s.dateDebut() == null ? droits.aujourdhui() : s.dateDebut());
        directions.save(d);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.CREATION,
                        "Création de « " + d.getLibelle() + " » (" + code + ") dans l'organigramme")
                .entite("direction", d.getId())
                .apres(instantane(d))
                .construire());
        return d;
    }

    /** Modification ou déplacement dans l'arbre (réorganisation). */
    @Transactional
    public Direction modifier(Long id, Saisie s, Integer version) {
        Direction d = charger(id);
        verifierVersion(d.getVersion(), version);
        Map<String, Object> avant = instantane(d);
        if (!d.isActif()) {
            throw new ErreurMetier("RETIREE", "Une direction retirée ne se modifie plus.");
        }
        TypeDirection ancienType = d.getType();
        TypeDirection type = ancienType.estFixe() || s.type() == null ? ancienType : s.type();
        boolean changeDeNiveau = niveau(type) != niveau(ancienType);
        if (type == TypeDirection.DIRECTION_GENERALE && !ancienType.estFixe()) {
            throw new ErreurMetier("DG_UNIQUE", "Il n'y a qu'une Direction générale.");
        }
        if (type == TypeDirection.CONSEIL_ADMINISTRATION && !ancienType.estFixe()) {
            throw new ErreurMetier("CA_UNIQUE", "Il n'y a qu'un Conseil d'administration.");
        }
        // Code laissé vide : recalculé si l'entité change de niveau, sinon inchangé.
        String saisi = normaliserCode(s.code());
        String ancienCode = d.getCode();
        Direction nouveauParent = ancienType.estFixe() ? d.getParent() : parentValide(type, s.parentId());
        if (!ancienType.estFixe() && estDansLeSousArbre(nouveauParent, d)) {
            throw new ErreurMetier("RATTACHEMENT_CIRCULAIRE",
                    "Une entité ne peut pas être rattachée à elle-même ni à une entité qui en dépend.");
        }
        String code = saisi != null ? saisi
                : changeDeNiveau ? genererCode(type, s.libelle(), s.sigle(), nouveauParent, d.getId()) : ancienCode;
        directions.trouverParCode(code).filter(autre -> !autre.getId().equals(id)).ifPresent(autre -> {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        });
        // Un service promu direction emmène ses sections, qui deviennent ses services (et l'inverse).
        List<Direction> descendants = changeDeNiveau ? descendants(d) : List.of();
        int ecart = niveau(type) - niveau(ancienType);
        for (Direction enfant : descendants) {
            int n = niveau(enfant.getType()) + ecart;
            if (n > niveau(TypeDirection.SECTION)) {
                throw new ErreurMetier("TROP_DE_NIVEAUX", "« " + enfant.getLibelle() + " » descendrait sous le niveau "
                        + "section. Déplacez ou retirez d'abord les entités rattachées les plus basses.");
            }
        }
        d.setCode(code);
        d.setLibelle(s.libelle().trim());
        d.setSigle(vide(s.sigle()));
        d.setDepartement(s.departement());
        d.setLocalite(vide(s.localite()));
        d.setResponsableId(responsableValide(type, s.responsableId(), d.getResponsableId()));
        d.setAdjointId(adjointValide(type, s.adjointId(), d.getResponsableId(), d.getAdjointId()));
        d.setType(type);
        d.setParent(nouveauParent);
        for (Direction enfant : descendants) {
            Map<String, Object> avantEnfant = instantane(enfant);
            enfant.setType(typeDeNiveau(niveau(enfant.getType()) + ecart));
            // Un code formé automatiquement à partir de celui de l'entité est renuméroté à son nouveau niveau
            // (les parents passent avant leurs enfants dans descendants()).
            if (!code.equals(ancienCode) && enfant.getCode().startsWith(ancienCode + "-")) {
                enfant.setCode(genererCode(enfant.getType(), enfant.getLibelle(), enfant.getSigle(),
                        enfant.getParent(), enfant.getId()));
            }
            audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                            "« " + enfant.getLibelle() + " » suit « " + d.getLibelle() + " » qui change de niveau")
                    .entite("direction", enfant.getId())
                    .avant(avantEnfant)
                    .apres(instantane(enfant))
                    .construire());
        }
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Modification de « " + d.getLibelle() + " » dans l'organigramme")
                .entite("direction", d.getId())
                .avant(avant)
                .apres(instantane(d))
                .construire());
        return d;
    }

    /**
     * Retrait avec date d'effet. Refusé tant que des entités rattachées sont actives ou que des comptes
     * y sont rattachés : il faut d'abord les déplacer. Les données déjà créées restent rattachées
     * à la direction retirée jusqu'à un transfert explicite (A.6).
     */
    @Transactional
    public Direction retirer(Long id, LocalDate dateFin, Integer version) {
        Direction d = charger(id);
        verifierVersion(d.getVersion(), version);
        if (d.getType() == TypeDirection.DIRECTION_GENERALE) {
            throw new ErreurMetier("DG_NON_RETIRABLE", "La Direction générale ne peut pas être retirée.");
        }
        if (d.getType() == TypeDirection.CONSEIL_ADMINISTRATION) {
            throw new ErreurMetier("CA_NON_RETIRABLE", "Le Conseil d'administration ne peut pas être retiré.");
        }
        if (!d.isActif()) {
            throw new ErreurMetier("DEJA_RETIREE", "Cette entité est déjà retirée.");
        }
        if (directions.compterEnfantsActifs(id) > 0) {
            throw new ErreurMetier("ENFANTS_ACTIFS",
                    "Retirez ou déplacez d'abord les entités rattachées à « " + d.getLibelle() + " ».");
        }
        long rattaches = utilisateurs.compterRattachesNonDesactives(id);
        if (rattaches > 0) {
            throw new ErreurMetier("AGENTS_RATTACHES", rattaches + " compte(s) sont encore rattachés à « "
                    + d.getLibelle() + " ». Changez d'abord leur rattachement.");
        }
        LocalDate fin = dateFin == null ? droits.aujourdhui() : dateFin;
        if (fin.isBefore(d.getDateDebut())) {
            throw new ErreurMetier("DATE_FIN", "La date de fin ne peut pas précéder la date de début.");
        }
        Map<String, Object> avant = instantane(d);
        d.setActif(false);
        d.setDateFin(fin);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.DESACTIVATION,
                        "Retrait de « " + d.getLibelle() + " » de l'organigramme au " + CompteService.jour(fin))
                .entite("direction", d.getId())
                .avant(avant)
                .apres(instantane(d))
                .construire());
        return d;
    }

    /**
     * Niveaux : conseil → DG → direction ou unité → service → section. Garantit l'absence de cycle
     * et quatre niveaux au plus sous la DG.
     */
    private Direction parentValide(TypeDirection type, Long parentId) {
        if (parentId == null) {
            throw new ErreurMetier("PARENT_OBLIGATOIRE", "Indiquez l'entité de rattachement.");
        }
        Direction parent = directions.findById(parentId)
                .orElseThrow(() -> new ErreurMetier("PARENT_INCONNU", "Entité de rattachement introuvable."));
        if (!parent.isActif()) {
            throw new ErreurMetier("PARENT_RETIRE", "L'entité de rattachement est retirée.");
        }
        if (!type.accepteCommeParent(parent.getType())) {
            throw new ErreurMetier("NIVEAU_INVALIDE", switch (type) {
                case DIRECTION -> "Une direction se rattache à la Direction générale.";
                case UNITE -> "Une unité se rattache à la Direction générale.";
                case CELLULE -> "Une cellule se rattache à la Direction générale.";
                case SERVICE -> "Un service se rattache à une direction, une unité ou une cellule.";
                case SECTION -> "Une section se rattache à un service.";
                case DIRECTION_GENERALE -> "La Direction générale se rattache au Conseil d'administration.";
                case CONSEIL_ADMINISTRATION -> "Le Conseil d'administration n'a pas de rattachement.";
            });
        }
        return parent;
    }

    /**
     * Entité de rang direction (direction ou unité) dont relève une entité : elle-même, ou l'ancêtre
     * de ce rang pour un service ou une section. Vide pour la Direction générale et le Conseil
     * d'administration. C'est le
     * responsable de cette entité (directeur ou coordonnateur) que visent les circuits de validation
     * qui parlent du « directeur ».
     */
    @Transactional(readOnly = true)
    public Optional<Direction> entiteDeRangDirection(Long directionId) {
        Direction d = charger(directionId);
        while (d != null && !d.getType().estDeRangDirection()) {
            d = d.getParent();
        }
        return Optional.ofNullable(d);
    }

    /**
     * Entité au nom de laquelle un rapport par direction compte une entité : sa direction, son unité ou sa
     * cellule ; à défaut l'entité elle-même (la Direction générale).
     */
    @Transactional(readOnly = true)
    public Map<Long, Long> directionsDeRapport() {
        return directions.toutes().stream().collect(Collectors.toMap(Direction::getId, OrganigrammeService::directionDeRapport));
    }

    /**
     * Entités que couvre le rapport d'une entité : elle-même et ce qui lui est rattaché. La Direction générale
     * ne couvre pas les directions, qui ont chacune leur rapport.
     */
    @Transactional(readOnly = true)
    public Set<Long> entitesDuRapport(Long directionId) {
        Direction racine = charger(directionId);
        return directions.toutes().stream()
                .filter(d -> estDansLeSousArbre(d, racine))
                .filter(d -> !racine.getType().estFixe() || directionDeRapport(d).equals(racine.getId()))
                .map(Direction::getId).collect(Collectors.toSet());
    }

    /** Remonte jusqu'à l'entité de rang direction dont dépend l'entité donnée. */
    private static Long directionDeRapport(Direction entite) {
        Direction d = entite;
        while (!d.getType().estDeRangDirection() && !d.getType().estFixe() && d.getParent() != null) {
            d = d.getParent();
        }
        return d.getId();
    }

    /**
     * Vérifie que le responsable existe et que ce niveau peut en avoir un (pas le Conseil d'administration). Un responsable
     * nouvellement désigné doit avoir un dossier du personnel ; celui déjà en place n'est pas remis en cause.
     */
    private Long responsableValide(TypeDirection type, Long responsableId, Long enPlace) {
        if (responsableId != null && type != null && !type.accueilleDesComptes()) {
            throw new ErreurMetier("SANS_COMPTE",
                    "Les membres du Conseil d'administration n'ont pas de compte : pas de responsable à désigner.");
        }
        if (responsableId != null && !responsableId.equals(enPlace)) {
            porteEntree.exigerDossier(utilisateurs.findById(responsableId)
                    .orElseThrow(() -> new ErreurMetier("RESPONSABLE_INCONNU", "Responsable introuvable.")));
        }
        return responsableId;
    }

    /** Le DGA (choix d'Orelus, 15 déc. 2026) : un adjoint, sans niveau propre, seulement à la DG. */
    private Long adjointValide(TypeDirection type, Long adjointId, Long responsableId, Long enPlace) {
        if (adjointId == null) {
            return null;
        }
        if (type != TypeDirection.DIRECTION_GENERALE) {
            throw new ErreurMetier("ADJOINT_DG_SEULEMENT",
                    "Seule la Direction générale a un adjoint (le directeur général adjoint).");
        }
        if (adjointId.equals(responsableId)) {
            throw new ErreurMetier("ADJOINT_RESPONSABLE", "Le directeur général adjoint doit être une autre personne que le DG.");
        }
        if (!adjointId.equals(enPlace)) {
            porteEntree.exigerDossier(utilisateurs.findById(adjointId)
                    .orElseThrow(() -> new ErreurMetier("ADJOINT_INCONNU", "Directeur général adjoint introuvable.")));
        }
        return adjointId;
    }

    Direction charger(Long id) {
        return directions.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Entité introuvable."));
    }

    static void verifierVersion(int actuelle, Integer attendue) {
        if (attendue != null && attendue != actuelle) {
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(Direction.class, actuelle);
        }
    }

    private static String normaliserCode(String code) {
        return code == null || code.isBlank() ? null : code.trim().toUpperCase();
    }

    /** Longueur maximale d'un code (colonne direction.code). */
    static final int LONGUEUR_CODE = 20;

    /**
     * Code attribué automatiquement, numéroté par niveau (choix d'Orelus, 15 déc. 2026) : DIR-01,
     * UNI-01, CEL-01 ; un service prend le code de son rattachement suivi de -S01 (DIR-01-S01) ; une
     * section, celui de son service suivi de -01 (DIR-01-S01-01). Ni le sigle ni le libellé n'entrent
     * dans le code : il ne change pas quand on renomme. Premier numéro libre.
     */
    String genererCode(TypeDirection type, String libelle, String sigle, Direction parent) {
        return genererCode(type, libelle, sigle, parent, null);
    }

    /**
     * Premier code libre pour ce niveau (DIR-01, UNI-01, DIR-01-S01…), raccourci s'il dépasse la longueur permise.
     */
    String genererCode(TypeDirection type, String libelle, String sigle, Direction parent, Long exclu) {
        String prefixe = switch (type == null ? TypeDirection.DIRECTION : type) {
            case DIRECTION -> "DIR-";
            case UNITE -> "UNI-";
            case CELLULE -> "CEL-";
            case SERVICE -> (parent == null ? "" : parent.getCode() + "-") + "S";
            case SECTION -> parent == null ? "SEC-" : parent.getCode() + "-";
            default -> "ENT-";
        };
        for (int n = 1; ; n++) {
            String numero = String.format("%02d", n);
            int place = LONGUEUR_CODE - numero.length();
            String code = (prefixe.length() <= place ? prefixe : prefixe.substring(0, place)) + numero;
            if (!prisParUneAutre(code, exclu)) {
                return code;
            }
        }
    }

    private boolean prisParUneAutre(String code, Long exclu) {
        return directions.trouverParCode(code).filter(autre -> !autre.getId().equals(exclu)).isPresent();
    }

    /** Profondeur sous la DG : 1 direction ou unité, 2 service, 3 section (0 pour le conseil et la DG). */
    private static int niveau(TypeDirection type) {
        return switch (type) {
            case CONSEIL_ADMINISTRATION, DIRECTION_GENERALE -> 0;
            case DIRECTION, UNITE, CELLULE -> 1;
            case SERVICE -> 2;
            case SECTION -> 3;
        };
    }

    private static TypeDirection typeDeNiveau(int niveau) {
        return niveau == 2 ? TypeDirection.SERVICE : TypeDirection.SECTION;
    }

    /** Entités rattachées, directement ou non, retirées comprises. */
    private List<Direction> descendants(Direction racine) {
        List<Direction> toutes = directions.toutes();
        List<Direction> resultat = new java.util.ArrayList<>();
        java.util.Deque<Long> a_voir = new java.util.ArrayDeque<>(List.of(racine.getId()));
        while (!a_voir.isEmpty()) {
            Long parentId = a_voir.pop();
            for (Direction x : toutes) {
                if (x.getParent() != null && x.getParent().getId().equals(parentId)) {
                    resultat.add(x);
                    a_voir.push(x.getId());
                }
            }
        }
        return resultat;
    }

    /** Vrai si le candidat est la racine ou l'un de ses descendants (évite de rattacher une entité à elle-même). */
    private static boolean estDansLeSousArbre(Direction candidat, Direction racine) {
        for (Direction x = candidat; x != null; x = x.getParent()) {
            if (x.getId().equals(racine.getId())) {
                return true;
            }
        }
        return false;
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** État de l'entité gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Direction d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", d.getCode());
        m.put("libelle", d.getLibelle());
        m.put("sigle", d.getSigle());
        m.put("type", d.getType().name());
        m.put("parent_id", d.getParent() == null ? null : d.getParent().getId());
        m.put("responsable_id", d.getResponsableId());
        m.put("adjoint_id", d.getAdjointId());
        m.put("departement", d.getDepartement() == null ? null : d.getDepartement().name());
        m.put("localite", d.getLocalite());
        m.put("actif", d.isActif());
        m.put("date_debut", String.valueOf(d.getDateDebut()));
        m.put("date_fin", d.getDateFin() == null ? null : String.valueOf(d.getDateFin()));
        return m;
    }
}
