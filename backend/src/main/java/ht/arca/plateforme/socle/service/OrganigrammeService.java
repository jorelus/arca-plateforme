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

    public OrganigrammeService(DirectionDepot directions, UtilisateurDepot utilisateurs, JournalAudit audit,
                               DroitsService droits) {
        this.directions = directions;
        this.utilisateurs = utilisateurs;
        this.audit = audit;
        this.droits = droits;
    }

    public record Saisie(String code, String libelle, String sigle, TypeDirection type, Long parentId,
                         Long responsableId, LocalDate dateDebut, Departement departement, String localite) {
    }

    @Transactional(readOnly = true)
    public List<Direction> lister() {
        return directions.toutes();
    }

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
        d.setResponsableId(responsableValide(s.type(), s.responsableId()));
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
        // Code laissé vide : on garde le code actuel.
        String code = normaliserCode(s.code()) == null ? d.getCode() : normaliserCode(s.code());
        directions.trouverParCode(code).filter(autre -> !autre.getId().equals(id)).ifPresent(autre -> {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        });
        d.setCode(code);
        d.setLibelle(s.libelle().trim());
        d.setSigle(vide(s.sigle()));
        d.setDepartement(s.departement());
        d.setLocalite(vide(s.localite()));
        d.setResponsableId(responsableValide(d.getType(), s.responsableId()));
        // Le conseil et la DG gardent leur niveau et leur place dans l'arbre.
        if (!d.getType().estFixe()) {
            TypeDirection type = s.type() == null ? d.getType() : s.type();
            // Une direction peut devenir une unité (et l'inverse) avec ses services : même rang.
            boolean memeRang = type.estDeRangDirection() && d.getType().estDeRangDirection();
            if (type != d.getType() && !memeRang && directions.compterEnfantsActifs(id) > 0) {
                throw new ErreurMetier("TYPE_AVEC_ENFANTS",
                        "Impossible de changer le niveau d'une entité qui a des entités rattachées actives.");
            }
            if (type == TypeDirection.DIRECTION_GENERALE) {
                throw new ErreurMetier("DG_UNIQUE", "Il n'y a qu'une Direction générale.");
            }
            if (type == TypeDirection.CONSEIL_ADMINISTRATION) {
                throw new ErreurMetier("CA_UNIQUE", "Il n'y a qu'un Conseil d'administration.");
            }
            d.setType(type);
            d.setParent(parentValide(type, s.parentId()));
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
                case SERVICE -> "Un service se rattache à une direction ou à une unité.";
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

    private Long responsableValide(TypeDirection type, Long responsableId) {
        if (responsableId != null && type != null && !type.accueilleDesComptes()) {
            throw new ErreurMetier("SANS_COMPTE",
                    "Les membres du Conseil d'administration n'ont pas de compte : pas de responsable à désigner.");
        }
        if (responsableId != null && !utilisateurs.existsById(responsableId)) {
            throw new ErreurMetier("RESPONSABLE_INCONNU", "Responsable introuvable.");
        }
        return responsableId;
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

    private static final java.util.Set<String> MOTS_VIDES = java.util.Set.of(
            "DE", "DES", "DU", "D", "LA", "LE", "LES", "L", "ET", "A", "AU", "AUX", "EN", "POUR", "SUR", "PAR");

    /**
     * Code attribué automatiquement : le sigle s'il est saisi, sinon les initiales du libellé sans les
     * petits mots (« Direction administrative et financière » → DAF). Un service ou une section reprend
     * le code de son entité de rattachement (DAF-SC, DAF-SC-SP). En cas de doublon : -2, -3…
     */
    String genererCode(TypeDirection type, String libelle, String sigle, Direction parent) {
        String base = lettres(sigle);
        if (base.isEmpty()) {
            base = initiales(libelle);
        }
        if (base.isEmpty()) {
            base = type == null ? "ENT" : type.name().substring(0, 3);
        }
        if (parent != null && (type == TypeDirection.SERVICE || type == TypeDirection.SECTION)) {
            base = parent.getCode() + "-" + base;
        }
        base = couper(base, LONGUEUR_CODE);
        String code = base;
        for (int n = 2; directions.trouverParCode(code).isPresent(); n++) {
            String suffixe = "-" + n;
            code = couper(base, LONGUEUR_CODE - suffixe.length()) + suffixe;
        }
        return code;
    }

    private static String sansAccents(String s) {
        return java.text.Normalizer.normalize(s == null ? "" : s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toUpperCase();
    }

    private static String lettres(String s) {
        return sansAccents(s).replaceAll("[^A-Z0-9]", "");
    }

    private static String initiales(String libelle) {
        StringBuilder sb = new StringBuilder();
        for (String mot : sansAccents(libelle).split("[^A-Z0-9]+")) {
            if (!mot.isEmpty() && !MOTS_VIDES.contains(mot)) {
                sb.append(mot.charAt(0));
            }
        }
        return sb.toString();
    }

    private static String couper(String s, int max) {
        String c = s.length() <= max ? s : s.substring(0, max);
        return c.endsWith("-") ? c.substring(0, c.length() - 1) : c;
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static Map<String, Object> instantane(Direction d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", d.getCode());
        m.put("libelle", d.getLibelle());
        m.put("sigle", d.getSigle());
        m.put("type", d.getType().name());
        m.put("parent_id", d.getParent() == null ? null : d.getParent().getId());
        m.put("responsable_id", d.getResponsableId());
        m.put("departement", d.getDepartement() == null ? null : d.getDepartement().name());
        m.put("localite", d.getLocalite());
        m.put("actif", d.isActif());
        m.put("date_debut", String.valueOf(d.getDateDebut()));
        m.put("date_fin", d.getDateFin() == null ? null : String.valueOf(d.getDateFin()));
        return m;
    }
}
