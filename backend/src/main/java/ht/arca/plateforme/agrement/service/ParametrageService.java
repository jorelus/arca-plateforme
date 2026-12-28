package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.depot.ModeleCertificatDepot;
import ht.arca.plateforme.agrement.depot.ParametresAgrementDepot;
import ht.arca.plateforme.agrement.depot.TypeCompagnieDepot;
import ht.arca.plateforme.agrement.domaine.ModeleCertificat;
import ht.arca.plateforme.agrement.domaine.ParametresAgrement;
import ht.arca.plateforme.agrement.domaine.TypeCompagnie;
import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Paramétrage du module, sans toucher au code : types de compagnie et modèles de certificat
 * (CER-05), signataire (CER-06), seuil de ressemblance des noms (D-27), format du numéro (CER-04).
 * Chaque changement est tracé au journal d'audit.
 */
@Service
public class ParametrageService {

    private final TypeCompagnieDepot types;
    private final ModeleCertificatDepot modeles;
    private final ParametresAgrementDepot parametres;
    private final JournalAudit audit;

    public ParametrageService(TypeCompagnieDepot types, ModeleCertificatDepot modeles,
                              ParametresAgrementDepot parametres, JournalAudit audit) {
        this.types = types;
        this.modeles = modeles;
        this.parametres = parametres;
        this.audit = audit;
    }

    public record SaisieType(String code, String libelle, Boolean actif) {
    }

    public record SaisieModele(Long typeId, String titre, String texte, String mentionBas) {
    }

    public record SaisieParametres(String signataireNom, String signataireFonction, BigDecimal seuilSimilarite,
                                   String formatNumero) {
    }

    // Types ------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<TypeCompagnie> types() {
        return types.findAllByOrderByLibelle();
    }

    @Transactional(readOnly = true)
    public TypeCompagnie type(Long id) {
        return types.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Type de compagnie introuvable."));
    }

    /** Crée un type et son premier modèle de certificat, à adapter ensuite. */
    @Transactional
    public TypeCompagnie creerType(SaisieType s) {
        String code = code(s.code());
        types.trouverParCode(code).ifPresent(t -> {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        });
        TypeCompagnie t = types.save(new TypeCompagnie(code, obligatoire(s.libelle(), "Le libellé")));
        modeles.save(new ModeleCertificat(t, "CERTIFICAT D'AGRÉMENT",
                "L'Autorité de Régulation et de Contrôle des Assurances (ARCA) certifie que {raison_sociale} "
                        + "est agréé(e) en qualité de " + t.getLibelle().toLowerCase(Locale.ROOT)
                        + ", conformément à la décision n° {reference_decision} du {date_decision}.\n\n"
                        + "Le présent certificat demeure valable jusqu'au retrait de l'agrément.",
                "Modèle provisoire, à remplacer par le texte validé par l'ARCA."));
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.CREATION,
                        "Création du type de compagnie « " + t.getLibelle() + " »")
                .entite("type_compagnie", t.getId()).apres(instantane(t)).construire());
        return t;
    }

    /** Modifie un type de compagnie ; son code reste unique. */
    @Transactional
    public TypeCompagnie modifierType(Long id, SaisieType s, Integer version) {
        TypeCompagnie t = type(id);
        verifierVersion(TypeCompagnie.class, t.getVersion(), version);
        Map<String, Object> avant = instantane(t);
        String code = code(s.code());
        types.trouverParCode(code).filter(autre -> !autre.getId().equals(id)).ifPresent(autre -> {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        });
        t.setCode(code);
        t.setLibelle(obligatoire(s.libelle(), "Le libellé"));
        if (s.actif() != null) {
            t.setActif(s.actif());
        }
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                        "Modification du type de compagnie « " + t.getLibelle() + " »")
                .entite("type_compagnie", t.getId()).avant(avant).apres(instantane(t)).construire());
        return t;
    }

    // Modèles ----------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ModeleCertificat> modeles() {
        return modeles.tous();
    }

    @Transactional(readOnly = true)
    public ModeleCertificat modeleActif(TypeCompagnie type) {
        return modeles.actifDuType(type.getId()).orElseThrow(() -> new ErreurMetier("AUCUN_MODELE",
                "Aucun modèle de certificat n'est défini pour le type « " + type.getLibelle() + " »."));
    }

    /**
     * Modifie le modèle actif d'un type. Les certificats déjà délivrés gardent le texte avec
     * lequel ils ont été produits.
     */
    @Transactional
    public ModeleCertificat modifierModele(Long id, SaisieModele s, Integer version) {
        ModeleCertificat m = modeles.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Modèle introuvable."));
        verifierVersion(ModeleCertificat.class, m.getVersion(), version);
        Map<String, Object> avant = instantane(m);
        m.setTitre(obligatoire(s.titre(), "Le titre"));
        m.setTexte(texte(s.texte()));
        m.setMentionBas(nettoyer(s.mentionBas()));
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                        "Modification du modèle de certificat « " + m.getType().getLibelle() + " »")
                .entite("modele_certificat", m.getId()).avant(avant).apres(instantane(m)).construire());
        return m;
    }

    // Paramètres -------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public ParametresAgrement parametres() {
        return parametres.findById(ParametresAgrement.ID).orElseThrow();
    }

    /** Modifie les paramètres du module (signataire, seuil de ressemblance, format du numéro). */
    @Transactional
    public ParametresAgrement modifierParametres(SaisieParametres s, Integer version) {
        ParametresAgrement p = parametres();
        verifierVersion(ParametresAgrement.class, p.getVersion(), version);
        Map<String, Object> avant = instantane(p);
        p.setSignataireNom(nettoyer(s.signataireNom()));
        p.setSignataireFonction(nettoyer(s.signataireFonction()));
        if (s.seuilSimilarite() != null) {
            if (s.seuilSimilarite().compareTo(new BigDecimal("0.10")) < 0 || s.seuilSimilarite().compareTo(BigDecimal.ONE) > 0) {
                throw new ErreurMetier("SEUIL_INVALIDE", "Le seuil de ressemblance est compris entre 0,10 et 1.");
            }
            p.setSeuilSimilarite(s.seuilSimilarite().setScale(2, java.math.RoundingMode.HALF_UP));
        }
        if (s.formatNumero() != null) {
            p.setFormatNumero(NumerotationCertificats.verifierFormat(s.formatNumero().trim()));
        }
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                        "Modification des paramètres des certificats (signataire, seuil, format)")
                .entite("parametres_agrement", p.getId()).avant(avant).apres(instantane(p)).construire());
        return p;
    }

    // Outils -----------------------------------------------------------------------------------

    /** Vérifie le texte d'un modèle : obligatoire, et sans champ inconnu. */
    private static String texte(String texte) {
        String t = obligatoire(texte, "Le texte du certificat");
        Set<String> inconnus = ChampsCertificat.inconnus(t);
        if (!inconnus.isEmpty()) {
            throw new ErreurMetier("CHAMP_INCONNU", "Champ inconnu dans le texte : {" + String.join("}, {", inconnus)
                    + "}. Champs possibles : {" + String.join("}, {", ChampsCertificat.CHAMPS.keySet()) + "}.");
        }
        return t;
    }

    static void verifierVersion(Class<?> type, int actuelle, Integer attendue) {
        if (attendue != null && attendue != actuelle) {
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(type, actuelle);
        }
    }

    static String nettoyer(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Texte nettoyé d'un champ obligatoire, ou une erreur qui nomme le champ. */
    static String obligatoire(String s, String champ) {
        if (s == null || s.isBlank()) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", champ + " est obligatoire.");
        }
        return s.trim();
    }

    /** Code nettoyé et mis en majuscules, ou une erreur s'il est mal formé. */
    private static String code(String code) {
        String c = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!c.matches("[A-Z0-9][A-Z0-9_-]{0,29}")) {
            throw new ErreurMetier("CODE_INVALIDE", "Le code s'écrit en majuscules, chiffres, - et _ (30 caractères au plus).");
        }
        return c;
    }

    /** État du type gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(TypeCompagnie t) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("code", t.getCode());
        v.put("libelle", t.getLibelle());
        v.put("actif", t.isActif());
        return v;
    }

    /** État du modèle gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(ModeleCertificat m) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("type", m.getType().getCode());
        v.put("titre", m.getTitre());
        v.put("texte", m.getTexte());
        v.put("mention_bas", m.getMentionBas());
        return v;
    }

    /** État des paramètres gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(ParametresAgrement p) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("signataire_nom", p.getSignataireNom());
        v.put("signataire_fonction", p.getSignataireFonction());
        v.put("seuil_similarite", p.getSeuilSimilarite());
        v.put("format_numero", p.getFormatNumero());
        return v;
    }
}
