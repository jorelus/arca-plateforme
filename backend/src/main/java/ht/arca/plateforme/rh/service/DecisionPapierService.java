package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.DecisionPapierDepot;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.depot.InterimDepot;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.domaine.DecisionPapier.Objet;
import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.Interim;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale.Titre;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Décisions que l'intérimaire extérieur du DG signe sur papier. Il n'a aucun accès à SIGA : le service concerné enregistre sa
 * décision, à son nom, avec le document signé (Orelus, 29 déc. 2026). Celui qui enregistre ne décide pas.
 *
 * <p>Le prêt interne du DG suit le même chemin : seul le ministre peut le refuser (Orelus, 30 déc. 2026), et il n'a pas de compte.
 *
 * <p>Chaque module garde sa demande, ses contrôles et ses notifications ; cette classe dit quel intérimaire a pu signer et
 * garde le document.
 */
@Service
public class DecisionPapierService {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final String MINISTRE = "Ministre de l'Économie et des Finances";
    private static final int NOM_MAX = 150;

    private final DecisionPapierDepot decisions;
    private final InterimDepot interims;
    private final DemandeCongeDepot conges;
    private final DecisionDirectionGenerale directionGenerale;
    private final UtilisateurDepot utilisateurs;
    private final StockageFichiers stockage;
    private final JournalAudit audit;
    private final Clock horloge;

    public DecisionPapierService(DecisionPapierDepot decisions, InterimDepot interims, DemandeCongeDepot conges,
                                 DecisionDirectionGenerale directionGenerale, UtilisateurDepot utilisateurs,
                                 StockageFichiers stockage, JournalAudit audit, Clock horloge) {
        this.decisions = decisions;
        this.interims = interims;
        this.conges = conges;
        this.directionGenerale = directionGenerale;
        this.utilisateurs = utilisateurs;
        this.stockage = stockage;
        this.audit = audit;
        this.horloge = horloge;
    }

    /**
     * Qui a pu signer, et les jours où il le pouvait (jamais après aujourd'hui).
     *
     * @param nom vide pour le ministre : celui qui enregistre l'écrit, comme sur le document
     */
    public record SignatairePapier(String nom, String fonction, LocalDate du, LocalDate au) {
    }

    /**
     * Le document signé et la date écrite dessus.
     *
     * @param signataire nom du ministre ; ignoré pour l'intérimaire, déjà connu
     */
    public record Document(String signataire, LocalDate signeeLe, String nom, String typeMime, InputStream contenu) {
    }

    /** Ce que la fiche d'une demande montre de la décision. */
    public record Vue(String signataire, LocalDate signeeLe, String enregistreePar, Instant enregistreeLe) {
    }

    public record Fichier(DecisionPapier decision, Resource contenu) {
    }

    /**
     * L'intérimaire extérieur qui a pu décider d'une demande encore en attente ; vide s'il n'y en a pas eu depuis qu'elle existe,
     * si personne n'en décide (demande personnelle du DG), ou si l'agent connecté est la personne concernée par un congé ou un
     * prêt : quelqu'un d'autre l'enregistre. L'appelant vérifie que l'agent connecté gère la demande.
     *
     * @param pouvoir permission de décider, comme pour {@link DecisionDirectionGenerale}
     */
    @Transactional(readOnly = true)
    public Optional<SignatairePapier> interimaire(String pouvoir, Long demandeurId, LocalDate depuis) {
        if (directionGenerale.sansDecideur(pouvoir, demandeurId)
                || DecisionDirectionGenerale.estPersonnelle(pouvoir) && DossierService.connecte().id().equals(demandeurId)) {
            return Optional.empty();
        }
        return dernier(depuis).map(this::vue);
    }

    /**
     * Le ministre, seul à décider d'un prêt interne du DG ; vide pour toute autre demande, ou si le DG l'enregistrait lui-même.
     * Il a pu signer depuis le jour de la demande.
     */
    @Transactional(readOnly = true)
    public Optional<SignatairePapier> ministre(Long demandeurId, Instant depuis) {
        return directionGenerale.sansDecideur(PermissionsRh.PRET_DECIDER, demandeurId) && !DossierService.connecte().id().equals(demandeurId)
                ? Optional.of(ministre(jour(depuis))) : Optional.empty();
    }

    private SignatairePapier ministre(LocalDate depuis) {
        return new SignatairePapier(null, MINISTRE, depuis, LocalDate.now(horloge));
    }

    /** Comme ci-dessus, pour une demande datée à la seconde. */
    @Transactional(readOnly = true)
    public Optional<SignatairePapier> interimaire(String pouvoir, Long demandeurId, Instant depuis) {
        return interimaire(pouvoir, demandeurId, jour(depuis));
    }

    /**
     * Garde la décision et son document. L'appelant a vérifié avec {@code interimaire} qu'elle est possible, et applique ensuite
     * la décision à la demande.
     *
     * @param depuis date de la demande, la même que pour {@code interimaire}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public DecisionPapier enregistrer(Module module, Objet objet, Long objetId, LocalDate depuis, Document doc) {
        Interim interim = dernier(depuis).orElseThrow(DecisionPapierService::impossible);
        SignatairePapier i = vue(interim);
        exigerDocument(doc, i.nom());
        if (horsPeriode(doc, i)) {
            throw new ErreurMetier("DATE_HORS_INTERIM", "La date de signature doit être comprise entre le " + JOUR.format(i.du())
                    + " et le " + JOUR.format(i.au()) + ", pendant l'intérim de " + i.nom() + ".");
        }
        return garder(module, objet, objetId, interim, i.nom(), i.fonction(), doc);
    }

    /** Garde la décision du ministre sur un prêt du DG ; mêmes conditions que {@code enregistrer}, avec {@code ministre}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public DecisionPapier enregistrerMinistre(Module module, Objet objet, Long objetId, LocalDate depuis, Document doc) {
        exigerDocument(doc, "le ministre");
        String nom = Textes.nettoyer(doc.signataire());
        if (nom == null || nom.length() > NOM_MAX) {
            throw new ErreurMetier("SIGNATAIRE_OBLIGATOIRE", "Indiquez le nom du ministre qui a signé, en " + NOM_MAX + " caractères au plus.");
        }
        SignatairePapier i = ministre(depuis);
        if (horsPeriode(doc, i)) {
            throw new ErreurMetier("DATE_SIGNATURE", "La date de signature se situe entre le " + JOUR.format(i.du())
                    + ", jour de la demande, et aujourd'hui.");
        }
        return garder(module, objet, objetId, null, nom, i.fonction(), doc);
    }

    private static void exigerDocument(Document doc, String signataire) {
        if (doc == null || doc.contenu() == null) {
            throw new ErreurMetier("DOCUMENT_OBLIGATOIRE", "Joignez le document signé par " + signataire + ".");
        }
    }

    private static boolean horsPeriode(Document doc, SignatairePapier i) {
        return doc.signeeLe() == null || doc.signeeLe().isBefore(i.du()) || doc.signeeLe().isAfter(i.au());
    }

    /** Écrit le document et la décision, une fois le signataire et la date vérifiés. */
    private DecisionPapier garder(Module module, Objet objet, Long objetId, Interim interim, String nom, String fonction, Document doc) {
        if (doc.typeMime() == null || !PieceService.TYPES_ACCEPTES.contains(doc.typeMime())) {
            throw new ErreurMetier("TYPE_REFUSE", "Format accepté : PDF, ou photo JPEG ou PNG.");
        }
        StockageFichiers.Ecrit e = stockage.ecrire("decisions/" + objet.name().toLowerCase(java.util.Locale.ROOT), doc.contenu());
        // Si la décision échoue ensuite, le fichier écrit ne doit pas rester orphelin.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int statut) {
                if (statut != STATUS_COMMITTED) {
                    stockage.supprimer(e.chemin());
                }
            }
        });
        if (e.taille() == 0) {
            throw new ErreurMetier("FICHIER_VIDE", "Le fichier est vide.");
        }
        DecisionPapier d = new DecisionPapier(objet, objetId, interim, nom, fonction, doc.signeeLe(), DossierService.connecte().id(),
                horloge.instant());
        d.joindre(doc.nom() == null || doc.nom().isBlank() ? "decision" : PieceService.nettoyerNom(doc.nom()), doc.typeMime(),
                e.taille(), e.empreinte(), e.chemin());
        decisions.save(d);
        audit.enregistrer(EvenementAudit.de(module, ActionAudit.CREATION, "Décision signée sur papier par " + d.getSignataire()
                        + " le " + JOUR.format(d.getSigneeLe()) + ", enregistrée avec le document")
                .entite("decision_papier", d.getId())
                .apres(Map.of("objet", objet.name(), "objet_id", objetId, "sha256", e.empreinte()))
                .construire());
        return d;
    }

    /** La décision sur papier d'une demande, pour sa fiche ; vide si elle a été décidée autrement. */
    @Transactional(readOnly = true)
    public Vue vue(Objet objet, Long objetId, String titre) {
        return trouver(objet, objetId, titre).map(d -> new Vue(d.getSignataire(), d.getSigneeLe(),
                utilisateurs.findById(d.getEnregistreePar()).map(Utilisateur::getNomComplet).orElse("—"), d.getEnregistreeLe()))
                .orElse(null);
    }

    /** Le document signé d'une demande que l'appelant a le droit de voir. */
    @Transactional(readOnly = true)
    public Fichier ouvrir(Objet objet, Long objetId, String titre) {
        DecisionPapier d = trouver(objet, objetId, titre)
                .orElseThrow(() -> ErreurMetier.introuvable("Aucun document signé pour cette décision."));
        return new Fichier(d, stockage.lire(d.getChemin()));
    }

    /** Refus de l'enregistrement, quand aucun intérimaire extérieur n'a pu signer. */
    public static ErreurMetier impossible() {
        return ErreurMetier.interdit("Aucune décision signée sur papier ne s'enregistre ici : la demande n'attend pas le DG, "
                + "aucun intérimaire extérieur ne l'a remplacé, ou elle ne relève pas de vous.");
    }

    public LocalDate jour(Instant instant) {
        return LocalDate.ofInstant(instant, horloge.getZone());
    }

    private Optional<DecisionPapier> trouver(Objet objet, Long objetId, String titre) {
        return Titre.INTERIM.name().equals(titre) || Titre.MINISTRE.name().equals(titre)
                ? decisions.findFirstByObjetAndObjetIdOrderByIdDesc(objet, objetId) : Optional.empty();
    }

    private Optional<Interim> dernier(LocalDate depuis) {
        return interims.exterieurs(LocalDate.now(horloge), depuis).stream().findFirst();
    }

    private SignatairePapier vue(Interim i) {
        DemandeConge c = conges.findById(i.getDemandeCongeId()).orElseThrow();
        LocalDate fin = c.getDateReprise().minusDays(1);
        LocalDate aujourdhui = LocalDate.now(horloge);
        return new SignatairePapier(i.getExterieurNom(), i.getExterieurFonction(), c.getDateDebut(), fin.isAfter(aujourdhui) ? aujourdhui : fin);
    }
}
