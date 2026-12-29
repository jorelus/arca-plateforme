package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.ComparaisonSignature;
import ht.arca.plateforme.rh.service.ImageSignature;
import ht.arca.plateforme.rh.service.SignatureAgentService;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.Perimetre;
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes;
import ht.arca.plateforme.vehicules.depot.DotationCarburantDepot;
import ht.arca.plateforme.vehicules.depot.SignatureBonsDepot;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.EntiteBons;
import ht.arca.plateforme.vehicules.domaine.SignatureBons;
import ht.arca.plateforme.vehicules.domaine.SignatureBons.Controle;
import ht.arca.plateforme.vehicules.domaine.SignatureBons.Recu;
import ht.arca.plateforme.vehicules.domaine.SignatureBons.Signataire;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réception signée des bons (Orelus, 28 déc. 2026) : la personne qui les reçoit, quelle qu'elle soit, signe à l'écran
 * de celle qui les remet, y confirme avec son propre compte, ou confirme plus tard depuis sa session. Une fois signée,
 * la remise ne change plus. La signature du dossier RH sert de deux façons : SIGA l'appose quand la personne confirme avec
 * son compte, et celui qui remet la compare à celle qui est tracée à l'écran.
 */
@Service
public class SignatureBonsService {

    /** Une remise est une dotation (direction, service, agent, membre du Conseil) ou un bon donné pour un véhicule. */
    public enum Genre { DOTATION, BON }

    /**
     * Signature à l'écran : {@code agentId} pour un agent de l'ARCA, {@code nom} pour une personne extérieure. Si l'agent a
     * une signature au dossier RH : celle qui a été montrée, l'avis de celui qui remet et, en cas de doute, sa raison.
     */
    public record SaisieSignature(String image, Long agentId, String nom, Integer version, Long signatureRhId,
                                  ComparaisonSignature comparaison, String motif) {
    }

    /** Ce que l'agent connecté peut confirmer : ses bons, et ceux des entités dont il suit les bons. */
    public record Destinataire(Long utilisateurId, Long agentId, Perimetre entites) {

        public boolean peutConfirmer(DotationCarburant d) {
            return d.isASigner() && !utilisateurId.equals(remettant(d))
                    && (d.getDirectionId() != null ? entites.couvre(d.getDirectionId()) : agentId != null && agentId.equals(d.getAgentId()));
        }

        public boolean peutConfirmer(BonCarburant b) {
            return b.isASigner() && !utilisateurId.equals(remettant(b)) && agentId != null && agentId.equals(b.getRetireParId());
        }
    }

    private final SignatureBonsDepot signatures;
    private final DotationCarburantDepot dotations;
    private final BonCarburantDepot bons;
    private final BonsNumerotes numeros;
    private final BonsEntiteService entites;
    private final VehiculeService vehicules;
    private final ParcService parc;
    private final AgentDepot agents;
    private final SignatureAgentService signaturesRh;
    private final NomsVehicules noms;
    private final CloisonnementService cloisonnement;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public SignatureBonsService(SignatureBonsDepot signatures, DotationCarburantDepot dotations, BonCarburantDepot bons, BonsNumerotes numeros,
                                BonsEntiteService entites, VehiculeService vehicules, ParcService parc, AgentDepot agents,
                                SignatureAgentService signaturesRh,
                                NomsVehicules noms, CloisonnementService cloisonnement, NotificationService notifications,
                                JournalAudit audit, Clock horloge) {
        this.signatures = signatures;
        this.dotations = dotations;
        this.bons = bons;
        this.numeros = numeros;
        this.entites = entites;
        this.vehicules = vehicules;
        this.parc = parc;
        this.agents = agents;
        this.signaturesRh = signaturesRh;
        this.noms = noms;
        this.cloisonnement = cloisonnement;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** L'agent connecté, avec ce qu'il peut confirmer. */
    @Transactional(readOnly = true)
    public Destinataire moi() {
        Agent dossier = vehicules.moi();
        return new Destinataire(CloisonnementService.utilisateurCourant().id(), dossier == null ? null : dossier.getId(),
                cloisonnement.perimetre(PermissionsVehicules.BONS_ENTITE));
    }

    /** Reçu signé, pour ceux qui suivent la remise et pour la personne qui l'a reçue. */
    @Transactional(readOnly = true)
    public SignatureBons lire(Genre genre, Long id) {
        SignatureBons s = (genre == Genre.DOTATION ? signatures.findByDotationId(id) : signatures.findByBonId(id))
                .orElseThrow(() -> ErreurMetier.introuvable("Signature introuvable."));
        EntiteBons r = trouver(genre, id);
        Destinataire moi = moi();
        boolean concerne = moi.agentId() != null && (moi.agentId().equals(s.getAgentId())
                || r instanceof DotationCarburant d && moi.agentId().equals(d.getAgentId())
                || r instanceof BonCarburant b && moi.agentId().equals(b.getRetireParId()));
        if (!concerne && !moi.utilisateurId().equals(s.getUtilisateurId()) && !parc.peutConsulter()
                && (r.getDirectionId() == null || !moi.entites().couvre(r.getDirectionId()))) {
            throw ErreurMetier.introuvable("Signature introuvable.");
        }
        return s;
    }

    /** À vérifier avant de demander un mot de passe : l'agent connecté remet bien ces bons, et ils restent à signer. */
    @Transactional(readOnly = true)
    public void exigerRemise(Genre genre, Long id, Integer version) {
        aSigner(genre, id, version);
        exigerRemettant(genre, trouver(genre, id));
    }

    /** Signature du dossier RH et photo de l'agent qui reçoit, pour celui qui lui remet les bons. */
    @Transactional
    public SignatureAgentService.Modele modele(Genre genre, Long id, Long agentId) {
        exigerRemise(genre, id, null);
        return signaturesRh.modele(vehicules.agentActif(agentId), Module.VEHICULES);
    }

    /** Signature du dossier, en cas de doute, pour ceux qui consultent le parc et vérifient. */
    @Transactional(readOnly = true)
    public byte[] signatureDuDossier(SignatureBons s) {
        return !s.isAVerifier() || !parc.peutConsulter() ? null
                : signaturesRh.parId(s.getSignatureRhId()).map(SignatureAgentService.Signature::image).orElse(null);
    }

    /** La personne signe au doigt ou à la souris sur l'écran de celle qui lui remet les bons. */
    @Transactional
    public SignatureBons signerALEcran(Genre genre, Long id, SaisieSignature s) {
        entites.verrouillerSoldes();
        EntiteBons r = aSigner(genre, id, s.version());
        exigerRemettant(genre, r);
        byte[] image = ImageSignature.lire(s.image(), "La personne qui reçoit les bons doit signer dans le cadre.");
        Agent agent = s.agentId() == null ? null : vehicules.agentActif(s.agentId());
        if (agent != null && Objects.equals(agent.getUtilisateurId(), moi().utilisateurId())) {
            throw soiMeme();
        }
        String nom = agent == null ? Saisies.obligatoire(s.nom(), 150, "Nom de la personne") : agent.getNomComplet();
        Long agentId = agent == null ? null : agent.getId();
        SignatureAgentService.Verdict v = signaturesRh.verdict(agentId, s.signatureRhId(), s.comparaison(), s.motif());
        SignatureBons signature = enregistrer(r, new Signataire(court(nom), agentId, null, image),
                new Controle(v.signatureId(), v.comparaison(), v.motif()), moi().utilisateurId());
        if (v.aVerifier()) {
            notifications.notifierTous(parc.directeurs(), Module.VEHICULES, "SIGNATURE_A_VERIFIER", "Signature à vérifier : " + nom,
                    signature.getBons() + ". Remis par " + signature.getRemisPar() + " malgré un doute sur la signature : " + v.motif(),
                    "/vehicules/carburant");
        }
        // La personne nommée apprend qu'on a signé en son nom : elle peut réagir si ce n'est pas elle.
        if (agent != null && agent.getUtilisateurId() != null) {
            notifications.notifier(agent.getUtilisateurId(), Module.VEHICULES, "RECEPTION_SIGNEE", "Réception de bons signée en votre nom",
                    signature.getBons() + ". Remis par " + signature.getRemisPar() + ". Si ce n'est pas vous, prévenez la logistique.",
                    "/vehicules/mes-bons");
        }
        return signature;
    }

    /** La personne a prouvé son identité avec son propre compte sur l'écran de celle qui lui remet les bons. */
    @Transactional
    public SignatureBons signerAvecSonCompte(Genre genre, Long id, Integer version, Long signataireId) {
        entites.verrouillerSoldes();
        EntiteBons r = aSigner(genre, id, version);
        exigerRemettant(genre, r);
        Long remettant = moi().utilisateurId();
        if (remettant.equals(signataireId)) {
            throw soiMeme();
        }
        return avecCompte(r, signataireId, remettant);
    }

    /** La personne confirme depuis sa propre session. */
    @Transactional
    public SignatureBons confirmer(Genre genre, Long id, Integer version) {
        entites.verrouillerSoldes();
        EntiteBons r = aSigner(genre, id, version);
        exigerDestinataire(r);
        return avecCompte(r, moi().utilisateurId(), remettant(r));
    }

    /** À vérifier avant de demander un mot de passe : ces bons sont bien pour l'agent connecté. */
    @Transactional(readOnly = true)
    public void exigerReception(Genre genre, Long id, Integer version) {
        exigerDestinataire(aSigner(genre, id, version));
    }

    // Outils -------------------------------------------------------------------------------------

    private SignatureBons enregistrer(EntiteBons r, Signataire s, Controle c, Long remisParId) {
        DotationCarburant d = r instanceof DotationCarburant x ? x : null;
        BonCarburant b = r instanceof BonCarburant x ? x : null;
        String beneficiaire = d != null ? noms.beneficiaire(d) : b.getNumero() + ", " + vehicules.trouver(b.getVehiculeId()).getLibelle();
        String remisPar = remisParId == null ? "Logistique" : noms.compte(remisParId);
        SignatureBons signature = signatures.saveAndFlush(new SignatureBons(d == null ? null : d.getId(), b == null ? null : b.getId(), s, c,
                new Recu(beneficiaire, detail(r), CarburantService.montant(r.getCoupures()), court(remisPar), remisParId), horloge.instant()));
        r.signer(s.nom(), signature.isAVerifier());
        if (d != null) {
            dotations.saveAndFlush(d);
        } else {
            bons.saveAndFlush(b);
        }
        Map<String, Object> trace = new TreeMap<>(Map.of("signataire", s.nom(), "bons", signature.getBons(), "remis_par", remisPar,
                "preuve", s.utilisateurId() != null ? "compte" : "signature à l'écran"));
        if (c.comparaison() != null) {
            trace.put("comparaison", c.comparaison().name());
        }
        if (c.motifDoute() != null) {
            trace.put("motif_doute", c.motifDoute());
        }
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.CREATION, "Réception de bons signée par " + s.nom() + " : " + beneficiaire)
                .entite(d != null ? "dotation_carburant" : "bon_carburant", d != null ? d.getId() : b.getId()).apres(trace).construire());
        return signature;
    }

    private EntiteBons trouver(Genre genre, Long id) {
        return genre == Genre.DOTATION
                ? dotations.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Dotation introuvable."))
                : bons.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Bon introuvable."));
    }

    /** La version garantit que la personne signe les bons qu'elle voit, pas une saisie corrigée entre-temps. */
    private EntiteBons aSigner(Genre genre, Long id, Integer version) {
        EntiteBons r = trouver(genre, id);
        if (r.isSignee()) {
            throw new ErreurMetier("DEJA_SIGNEE", "La réception de ces bons est déjà signée.");
        }
        if (!r.isASigner()) {
            throw new ErreurMetier("RIEN_A_SIGNER", "Il n'y a pas de bons remis à signer.");
        }
        Saisies.verifierVersion(r.getClass(), r.getVersion(), version);
        return r;
    }

    /** Une dotation est remise par la logistique ; un bon, par la logistique ou par l'entité qui le donne. */
    private void exigerRemettant(Genre genre, EntiteBons r) {
        if (genre == Genre.DOTATION || r.getDirectionId() == null) {
            parc.exigerGestion();
        } else {
            entites.exigerSaisie(r.getDirectionId());
        }
    }

    private void exigerDestinataire(EntiteBons r) {
        Destinataire moi = moi();
        if (moi.utilisateurId().equals(remettant(r))) {
            throw soiMeme();
        }
        if (!(r instanceof DotationCarburant d ? moi.peutConfirmer(d) : moi.peutConfirmer((BonCarburant) r))) {
            throw ErreurMetier.interdit("Ces bons ne vous sont pas destinés.");
        }
    }

    /** Dernière personne à avoir saisi la remise. */
    private static Long remettant(EntiteBons r) {
        return r.getModifiePar() != null ? r.getModifiePar() : r.getCreePar();
    }

    /** La personne a prouvé son identité avec son compte : SIGA appose la signature de son dossier, s'il y en a une. */
    private SignatureBons avecCompte(EntiteBons r, Long utilisateurId, Long remisParId) {
        Long agentId = agents.findByUtilisateurId(utilisateurId).map(Agent::getId).orElse(null);
        SignatureAgentService.Signature s = signaturesRh.courante(agentId).orElse(null);
        return enregistrer(r, new Signataire(court(noms.compte(utilisateurId)), agentId, utilisateurId, s == null ? null : s.image()),
                new Controle(s == null ? null : s.id(), null, null), remisParId);
    }

    private static ErreurMetier soiMeme() {
        return ErreurMetier.interdit("Celui qui remet les bons ne signe pas leur réception.");
    }

    private static String court(String nom) {
        return nom.length() <= 150 ? nom : nom.substring(0, 150);
    }

    /** « 2 bons de 500 gourdes (A098 à A099) », pour chaque valeur. */
    private String detail(EntiteBons r) {
        List<BonsNumerotes.Plage> plages = r instanceof DotationCarburant d ? numeros.plagesDesDotations(List.of(d.getId()))
                : numeros.plagesDesBons(List.of(((BonCarburant) r).getId()));
        return new TreeMap<>(r.getCoupures()).entrySet().stream().map(e -> {
            String series = plages.stream().filter(p -> p.valeur() == e.getKey())
                    .map(p -> p.nombre() == 1 ? p.premier() : p.premier() + " à " + p.dernier()).collect(Collectors.joining(", "));
            return e.getValue() + (e.getValue() > 1 ? " bons de " : " bon de ") + e.getKey() + " gourdes" + (series.isEmpty() ? "" : " (" + series + ")");
        }).collect(Collectors.joining(", "));
    }
}
