package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.depot.CertificatDepot;
import ht.arca.plateforme.agrement.depot.ImpressionDepot;
import ht.arca.plateforme.agrement.domaine.Certificat;
import ht.arca.plateforme.agrement.domaine.Compagnie;
import ht.arca.plateforme.agrement.domaine.DecisionAgrement;
import ht.arca.plateforme.agrement.domaine.Impression;
import ht.arca.plateforme.agrement.domaine.ModeleCertificat;
import ht.arca.plateforme.agrement.domaine.NatureImpression;
import ht.arca.plateforme.agrement.domaine.ParametresAgrement;
import ht.arca.plateforme.agrement.domaine.StatutCertificat;
import ht.arca.plateforme.agrement.domaine.StatutCompagnie;
import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.Perimetre;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Certificats d'agrément (CER-04, CER-07, CER-08, RG-09 à RG-12) : génération numérotée sans trou,
 * réimpression en duplicata, annulation, et suivi des décisions (suspension, levée, retrait).
 * Toute impression est inscrite avec l'empreinte du PDF remis et tracée au journal.
 */
@Service
public class CertificatService implements ObservateurDecision, GardeAnnulationFiche {

    private final CertificatDepot certificats;
    private final ImpressionDepot impressions;
    private final CompagnieService compagnies;
    private final ParametrageService parametrage;
    private final CertificatPdf pdf;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final JdbcClient jdbc;
    private final Clock horloge;

    public CertificatService(CertificatDepot certificats, ImpressionDepot impressions,
                             @org.springframework.context.annotation.Lazy CompagnieService compagnies,
                             ParametrageService parametrage, CertificatPdf pdf, CloisonnementService cloisonnement,
                             DroitsService droits, JournalAudit audit, JdbcClient jdbc, Clock horloge) {
        this.certificats = certificats;
        this.impressions = impressions;
        this.compagnies = compagnies;
        this.parametrage = parametrage;
        this.pdf = pdf;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.audit = audit;
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    /** Un certificat et le PDF imprimé à l'instant. */
    public record Imprime(Certificat certificat, Impression impression, byte[] pdf) {
    }

    public record Criteres(String texte, Long compagnieId, Long typeId, StatutCertificat statut, LocalDate du,
                           LocalDate au) {
    }

    // Génération -------------------------------------------------------------------------------

    /**
     * Génère le certificat de l'approbation en vigueur d'une compagnie (RG-09) : numéro suivant
     * de l'année (RG-10), texte du modèle de son type, signataire du moment, PDF prêt à imprimer.
     */
    @Transactional
    public Imprime generer(Long compagnieId) {
        Compagnie c = compagnies.lisible(compagnieId);
        cloisonnement.exigerAcces(PermissionsAgrement.CERTIFICAT_GENERER, c.getDirectionId());
        if (c.getStatut() != StatutCompagnie.AGREEE) {
            throw new ErreurMetier("COMPAGNIE_NON_AGREEE",
                    "Un certificat ne se génère que pour une compagnie agréée (statut actuel : " + c.getStatut() + ").");
        }
        if (!c.isFicheControlee()) {
            throw new ErreurMetier("FICHE_A_CONTROLER",
                    "Cette fiche reprise de SYSADEC doit d'abord être contrôlée.");
        }
        DecisionAgrement approbation = compagnies.approbationEnVigueur(c.getId()).orElseThrow(() -> new ErreurMetier(
                "DECISION_MANQUANTE", "Enregistrez d'abord la décision d'approbation (référence et date) : RG-09."));
        List<Certificat> existants = certificats.enCoursPourDecision(approbation.getId());
        if (!existants.isEmpty()) {
            throw new ErreurMetier("DEJA_DELIVRE", "Le certificat n° " + existants.getFirst().getNumero()
                    + " a déjà été délivré pour cette approbation : réimprimez-le si besoin.", HttpStatus.CONFLICT)
                    .avec("certificatId", existants.getFirst().getId());
        }
        ParametresAgrement p = parametrage.parametres();
        if (p.getSignataireNom() == null || p.getSignataireFonction() == null) {
            throw new ErreurMetier("SIGNATAIRE_MANQUANT",
                    "Le nom et la fonction du signataire ne sont pas encore paramétrés.");
        }
        ModeleCertificat modele = parametrage.modeleActif(c.getType());

        LocalDate aujourdhui = droits.aujourdhui();
        int annee = aujourdhui.getYear();
        int rang = rangSuivant(annee);
        String numero = NumerotationCertificats.formater(p.getFormatNumero(), annee, rang);

        Map<String, String> valeurs = new HashMap<>();
        valeurs.put("raison_sociale", c.getRaisonSociale());
        valeurs.put("sigle", c.getSigle());
        valeurs.put("type", c.getType().getLibelle());
        valeurs.put("identifiant_legal", c.getIdentifiantLegal());
        valeurs.put("adresse", c.getAdresse());
        valeurs.put("representant", c.getRepresentant());
        valeurs.put("numero", numero);
        valeurs.put("reference_decision", approbation.getReference());
        valeurs.put("date_decision", CertificatPdf.dateLongue(approbation.getDateDecision()));
        valeurs.put("date_emission", CertificatPdf.dateLongue(aujourdhui));

        Certificat cert = certificats.saveAndFlush(new Certificat(numero, annee, rang, c, approbation.getId(),
                modele.getId(), aujourdhui, ChampsCertificat.remplir(modele.getTitre(), valeurs),
                ChampsCertificat.remplir(modele.getTexte(), valeurs),
                ChampsCertificat.remplir(modele.getMentionBas(), valeurs), p.getSignataireNom(),
                p.getSignataireFonction()));
        Imprime imprime = imprimer(cert, NatureImpression.ORIGINAL, null);
        Map<String, Object> apres = new LinkedHashMap<>();
        apres.put("numero", numero);
        apres.put("compagnie", c.getRaisonSociale());
        apres.put("decision", approbation.getReference());
        apres.put("signataire", p.getSignataireNom());
        apres.put("empreinte_sha256", imprime.impression().getEmpreinteSha256());
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.IMPRESSION,
                        "Génération du certificat n° " + numero + " de « " + c.getRaisonSociale() + " »")
                .entite("certificat", cert.getId()).apres(apres).construire());
        return imprime;
    }

    /** Réimpression sous le même numéro, avec la mention duplicata (CER-07, RG-11). */
    @Transactional
    public Imprime reimprimer(Long id, String motif) {
        Certificat cert = lisible(id);
        cloisonnement.exigerAcces(PermissionsAgrement.CERTIFICAT_REIMPRIMER, cert.getDirectionId());
        String m = ParametrageService.obligatoire(motif, "Le motif de la réimpression");
        if (cert.getStatut() != StatutCertificat.VALIDE) {
            throw new ErreurMetier("REIMPRESSION_IMPOSSIBLE", switch (cert.getStatut()) {
                case ANNULE -> "Un certificat annulé ne se réimprime pas (RG-11).";
                case SUSPENDU -> "L'agrément est suspendu : le certificat ne se réimprime pas.";
                default -> "L'agrément a été retiré : le certificat ne se réimprime pas.";
            });
        }
        Imprime imprime = imprimer(cert, NatureImpression.DUPLICATA, m);
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.REIMPRESSION,
                        "Réimpression du certificat n° " + cert.getNumero() + " : " + m)
                .entite("certificat", cert.getId())
                .apres(Map.of("motif", m, "empreinte_sha256", imprime.impression().getEmpreinteSha256()))
                .construire());
        return imprime;
    }

    /**
     * Annulation (erreur de saisie, par exemple ; CER-08) : le certificat reste au registre avec
     * son numéro, jamais réattribué (RG-10). L'approbation peut alors recevoir un nouveau certificat.
     */
    @Transactional
    public Certificat annuler(Long id, String motif, Integer version) {
        Certificat cert = lisible(id);
        cloisonnement.exigerAcces(PermissionsAgrement.CERTIFICAT_ANNULER, cert.getDirectionId());
        ParametrageService.verifierVersion(Certificat.class, cert.getVersion(), version);
        String m = ParametrageService.obligatoire(motif, "Le motif de l'annulation");
        if (cert.getStatut() == StatutCertificat.ANNULE || cert.getStatut() == StatutCertificat.RETIRE) {
            throw new ErreurMetier("ANNULATION_IMPOSSIBLE", cert.getStatut() == StatutCertificat.ANNULE
                    ? "Ce certificat est déjà annulé." : "L'agrément a été retiré : le certificat ne s'annule plus.");
        }
        StatutCertificat avant = cert.getStatut();
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        cert.annuler(m, horloge.instant(), u == null ? null : u.id());
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.ANNULATION,
                        "Annulation du certificat n° " + cert.getNumero() + " : " + m)
                .entite("certificat", cert.getId()).avant(Map.of("statut", avant.name()))
                .apres(Map.of("statut", StatutCertificat.ANNULE.name(), "motif", m)).construire());
        return cert;
    }

    // Consultation -----------------------------------------------------------------------------

    /** Registre des certificats (CER-09). Chaque recherche est tracée (D-16). */
    @Transactional
    public Page<Certificat> rechercher(Criteres cr, Pageable page) {
        Page<Certificat> resultat = chercher(cr, page);
        audit.tracerConsultation(Module.AGREMENT, "registre_certificats", null,
                "Consultation du registre des certificats" + resume(cr));
        return resultat;
    }

    /** Recherche dans le registre, limitée aux entités que l'agent connecté peut consulter. */
    @Transactional(readOnly = true)
    public Page<Certificat> chercher(Criteres cr, Pageable page) {
        Perimetre p = perimetreLecture();
        if (p.estVide()) {
            return Page.empty(page);
        }
        String t = cr.texte() == null || cr.texte().isBlank() ? null : cr.texte().trim().toUpperCase();
        String normalise = t == null ? null : NormalisationNom.normaliser(t);
        // Un numéro (2027-0042) garde ses chiffres et son tiret ; un nom est comparé normalisé.
        String recherche = t == null ? null : (t.matches("[0-9A-Z/_.\\- ]*[0-9][0-9A-Z/_.\\- ]*") ? t : normalise);
        return certificats.rechercher(p.touteLArca(), p.touteLArca() ? Set.of(-1L) : p.directions(), recherche,
                cr.compagnieId(), cr.typeId(), cr.statut(), cr.du(), cr.au(), page);
    }

    /** Ouvre un certificat : consultation tracée (D-16). */
    @Transactional
    public Certificat consulter(Long id) {
        Certificat c = lisible(id);
        audit.tracerConsultation(Module.AGREMENT, "certificat", c.getId(),
                "Consultation du certificat n° " + c.getNumero());
        return c;
    }

    /** Le certificat, s'il est dans le périmètre de l'agent connecté ; sinon il est dit introuvable. */
    @Transactional(readOnly = true)
    public Certificat lisible(Long id) {
        Certificat c = certificats.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Certificat introuvable."));
        if (!perimetreLecture().couvre(c.getDirectionId())) {
            throw ErreurMetier.introuvable("Certificat introuvable.");
        }
        return c;
    }

    @Transactional(readOnly = true)
    public List<Impression> impressions(Long certificatId) {
        return impressions.findByCertificatIdOrderByImprimeLeAscIdAsc(certificatId);
    }

    @Transactional(readOnly = true)
    public List<Certificat> deLaCompagnie(Long compagnieId) {
        return certificats.deLaCompagnie(compagnieId);
    }

    public boolean peut(String permission, Long directionId) {
        return cloisonnement.perimetre(permission).couvre(directionId);
    }

    // Décisions et fiches ----------------------------------------------------------------------

    /** Le certificat en cours suit la compagnie : suspendu, rétabli ou retiré (B.12, D-26). */
    @Override
    public void decisionEnregistree(Compagnie compagnie, DecisionAgrement decision) {
        for (Certificat cert : certificats.deLaCompagnie(compagnie.getId())) {
            StatutCertificat s = cert.getStatut();
            StatutCertificat nouveau = switch (decision.getNature()) {
                case SUSPENSION -> s == StatutCertificat.VALIDE ? StatutCertificat.SUSPENDU : s;
                case LEVEE_SUSPENSION -> s == StatutCertificat.SUSPENDU ? StatutCertificat.VALIDE : s;
                case RETRAIT -> s == StatutCertificat.VALIDE || s == StatutCertificat.SUSPENDU ? StatutCertificat.RETIRE : s;
                case APPROBATION -> s;
            };
            if (nouveau != s) {
                cert.setStatut(nouveau);
                audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                                "Certificat n° " + cert.getNumero() + " : " + s + " → " + nouveau
                                        + " (décision " + decision.getReference() + ")")
                        .entite("certificat", cert.getId()).avant(Map.of("statut", s.name()))
                        .apres(Map.of("statut", nouveau.name())).construire());
            }
        }
    }

    /** Une fiche qui a reçu un certificat ne s'annule plus : on annule d'abord le certificat. */
    @Override
    public void verifierAnnulationFiche(Compagnie compagnie) {
        boolean delivre = certificats.deLaCompagnie(compagnie.getId()).stream()
                .anyMatch(c -> c.getStatut() != StatutCertificat.ANNULE);
        if (delivre) {
            throw new ErreurMetier("CERTIFICAT_DELIVRE",
                    "Un certificat a été délivré à cette compagnie : annulez-le d'abord, ou enregistrez un retrait.");
        }
    }

    // Outils -----------------------------------------------------------------------------------

    /** Numéro suivant de l'année ; la ligne reste verrouillée jusqu'à la fin de la transaction. */
    private int rangSuivant(int annee) {
        jdbc.sql("INSERT INTO agrement.compteur_certificat (annee) VALUES (?) ON CONFLICT (annee) DO NOTHING")
                .param(annee).update();
        return jdbc.sql("""
                        UPDATE agrement.compteur_certificat SET dernier_rang = dernier_rang + 1
                        WHERE annee = ? RETURNING dernier_rang""")
                .param(annee).query(Integer.class).single();
    }

    /** Produit le PDF et garde une trace de l'impression, avec l'empreinte du fichier. */
    private Imprime imprimer(Certificat cert, NatureImpression nature, String motif) {
        Instant maintenant = horloge.instant();
        byte[] octets = pdf.produire(cert, nature == NatureImpression.DUPLICATA, maintenant);
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        Impression i = impressions.save(new Impression(cert.getId(), nature, motif, sha256(octets), octets.length,
                maintenant, u == null ? null : u.id()));
        return new Imprime(cert, i, octets);
    }

    /** Entités visibles : consulter le registre, gérer les compagnies ou générer un certificat suffit à lire. */
    private Perimetre perimetreLecture() {
        Perimetre union = Perimetre.VIDE;
        for (String perm : List.of(PermissionsAgrement.REGISTRE_CONSULTER, PermissionsAgrement.COMPAGNIE_GERER,
                PermissionsAgrement.CERTIFICAT_GENERER)) {
            Perimetre p = cloisonnement.perimetre(perm);
            if (p.touteLArca()) {
                return Perimetre.TOUTE_L_ARCA;
            }
            Set<Long> d = new java.util.HashSet<>(union.directions());
            d.addAll(p.directions());
            union = d.isEmpty() ? Perimetre.VIDE : new Perimetre(false, Set.copyOf(d));
        }
        return union;
    }

    /** Les filtres utilisés, en clair, pour le journal d'audit. */
    private static String resume(Criteres cr) {
        StringBuilder sb = new StringBuilder();
        if (cr.texte() != null && !cr.texte().isBlank()) sb.append(" ; texte « ").append(cr.texte().trim()).append(" »");
        if (cr.compagnieId() != null) sb.append(" ; compagnie ").append(cr.compagnieId());
        if (cr.typeId() != null) sb.append(" ; type ").append(cr.typeId());
        if (cr.statut() != null) sb.append(" ; statut ").append(cr.statut());
        if (cr.du() != null) sb.append(" ; du ").append(cr.du());
        if (cr.au() != null) sb.append(" ; au ").append(cr.au());
        return sb.toString();
    }

    /** Empreinte SHA-256 d'un fichier. */
    static String sha256(byte[] octets) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
