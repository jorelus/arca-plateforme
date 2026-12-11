package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.PieceJointeDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.CategoriePiece;
import ht.arca.plateforme.rh.domaine.PieceJointe;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Pièces du dossier du personnel (RH-01) : PDF, images, documents bureautiques. Le gestionnaire RH
 * les ajoute et les retire ; l'agent voit les siennes. Chaque ouverture d'une pièce par un autre que
 * l'agent est tracée, comme le dossier.
 */
@Service
public class PieceService {

    static final Set<String> TYPES_ACCEPTES = Set.of(
            "application/pdf", "image/jpeg", "image/png",
            "application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final DossierService dossiers;
    private final PieceJointeDepot pieces;
    private final StockageFichiers stockage;
    private final JournalAudit audit;

    public PieceService(DossierService dossiers, PieceJointeDepot pieces, StockageFichiers stockage, JournalAudit audit) {
        this.dossiers = dossiers;
        this.pieces = pieces;
        this.stockage = stockage;
        this.audit = audit;
    }

    /** Une pièce à envoyer : son contenu et ce qu'il faut pour le téléchargement. */
    public record Fichier(PieceJointe piece, Resource contenu) {
    }

    @Transactional(readOnly = true)
    public List<PieceJointe> lister(Long agentId) {
        Agent a = dossiers.visible(agentId);
        return pieces.findByAgentIdAndRetireeFalseOrderByCreeLeDescIdDesc(a.getId());
    }

    @Transactional
    public PieceJointe ajouter(Long agentId, CategoriePiece categorie, String libelle, String nomFichier,
                               String typeMime, InputStream contenu) {
        return ajouter(agentId, categorie, libelle, null, null, nomFichier, typeMime, contenu);
    }

    /** Ajoute une pièce avec la date et la référence du document (lettre, décision), facultatives. */
    @Transactional
    public PieceJointe ajouter(Long agentId, CategoriePiece categorie, String libelle, LocalDate dateDocument,
                               String reference, String nomFichier, String typeMime, InputStream contenu) {
        String ref = Textes.nettoyer(reference);
        if (ref != null && ref.length() > 100) {
            throw new ErreurMetier("TEXTE_TROP_LONG", "Référence : 100 caractères au plus.");
        }
        PieceJointe p = enregistrer(dossiers.gerable(agentId), categorie, libelle, nomFichier, typeMime, contenu);
        p.decrire(dateDocument, ref);
        return p;
    }

    /**
     * Range une pièce dans le dossier d'un agent dont l'accès a déjà été vérifié par l'appelant
     * (justificatif d'une demande de congé, par exemple).
     */
    @Transactional
    public PieceJointe enregistrer(Agent a, CategoriePiece categorie, String libelle, String nomFichier,
                                   String typeMime, InputStream contenu) {
        if (categorie == null || Textes.nettoyer(libelle) == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "La nature et l'intitulé de la pièce sont obligatoires.");
        }
        if (typeMime == null || !TYPES_ACCEPTES.contains(typeMime)) {
            throw new ErreurMetier("TYPE_REFUSE", "Format accepté : PDF, JPEG, PNG, Word ou Excel.");
        }
        StockageFichiers.Ecrit e = stockage.ecrire("rh/" + a.getId(), contenu);
        // Si la transaction échoue, le fichier écrit ne doit pas rester orphelin.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int statut) {
                    if (statut != STATUS_COMMITTED) {
                        stockage.supprimer(e.chemin());
                    }
                }
            });
        }
        if (e.taille() == 0) {
            throw new ErreurMetier("FICHIER_VIDE", "Le fichier est vide.");
        }
        String nom = nomFichier == null || nomFichier.isBlank() ? "piece" : nettoyerNom(nomFichier);
        PieceJointe p = pieces.save(new PieceJointe(a.getId(), categorie, libelle.trim(), nom, typeMime,
                e.taille(), e.empreinte(), e.chemin()));
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.CREATION,
                        "Pièce ajoutée au dossier " + a.getMatricule() + " : " + p.getLibelle())
                .entite("piece_jointe", p.getId())
                .apres(Map.of("agent_id", a.getId(), "categorie", categorie.name(), "taille", e.taille(),
                        "sha256", e.empreinte()))
                .construire());
        return p;
    }

    @Transactional
    public Fichier ouvrir(Long agentId, Long pieceId) {
        return ouvrir(dossiers.visible(agentId), pieceId);
    }

    /** Ouvre une pièce d'un agent dont l'accès a déjà été vérifié par l'appelant ; tracé comme le dossier. */
    @Transactional
    public Fichier ouvrir(Agent a, Long pieceId) {
        PieceJointe p = piece(a, pieceId);
        if (!DossierService.estLuiMeme(a, DossierService.connecte())) {
            audit.tracerConsultation(Module.RH, "piece_jointe", p.getId(),
                    "Ouverture d'une pièce du dossier " + a.getMatricule() + " : " + p.getLibelle());
        }
        return new Fichier(p, stockage.lire(p.getChemin()));
    }

    @Transactional
    public PieceJointe retirer(Long agentId, Long pieceId, String motif) {
        Agent a = dossiers.gerable(agentId);
        PieceJointe p = piece(a, pieceId);
        if (Textes.nettoyer(motif) == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Le motif du retrait est obligatoire.");
        }
        p.retirer(motif.trim());
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.ANNULATION,
                        "Pièce retirée du dossier " + a.getMatricule() + " : " + p.getLibelle())
                .entite("piece_jointe", p.getId())
                .apres(Map.of("motif", motif.trim()))
                .construire());
        return p;
    }

    private PieceJointe piece(Agent a, Long pieceId) {
        return pieces.findById(pieceId).filter(p -> p.getAgentId().equals(a.getId()) && !p.isRetiree())
                .orElseThrow(() -> ErreurMetier.introuvable("Pièce introuvable."));
    }

    private static String nettoyerNom(String nom) {
        String n = nom.replaceAll("[\\\\/]", "_").replaceAll("[\\p{Cntrl}\"]", "");
        return n.length() > 255 ? n.substring(n.length() - 255) : n;
    }

}
