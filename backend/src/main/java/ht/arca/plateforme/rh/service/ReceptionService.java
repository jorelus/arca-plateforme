package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.ComparaisonSignature;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.service.RemisesASigner.Remise;
import ht.arca.plateforme.rh.service.SignatureAgentService.Modele;
import ht.arca.plateforme.rh.service.SignatureAgentService.Signature;
import ht.arca.plateforme.rh.service.SignatureAgentService.Verdict;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réception signée des biens et des articles du stock (Orelus, 28 déc. 2026), avec les mêmes règles que celle des bons : la
 * personne signe à l'écran de celle qui remet, y confirme avec son propre compte, ou confirme depuis sa session. Celui qui
 * remet ne signe jamais, et le reçu ne change plus.
 */
@Service
public class ReceptionService {

    private final Map<String, RemisesASigner> sources;
    private final SignatureAgentService signatures;
    private final AgentDepot agents;
    private final UtilisateurDepot utilisateurs;
    private final JdbcClient jdbc;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public ReceptionService(List<RemisesASigner> sources, SignatureAgentService signatures, AgentDepot agents,
                            UtilisateurDepot utilisateurs, JdbcClient jdbc, NotificationService notifications,
                            JournalAudit audit, Clock horloge) {
        this.sources = sources.stream().collect(Collectors.toMap(RemisesASigner::objet, Function.identity()));
        this.signatures = signatures;
        this.agents = agents;
        this.utilisateurs = utilisateurs;
        this.jdbc = jdbc;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** Signature à l'écran ; mêmes champs que pour les bons. */
    public record Saisie(String image, Long agentId, String nom, Long signatureRhId, ComparaisonSignature comparaison, String motif) {
    }

    /** Où en est la signature d'une remise, et ce que l'agent connecté peut faire. */
    public record Etat(Long id, String beneficiaire, String contenu, Long agentId, String agent, boolean aSigner, boolean signee,
                       boolean aVerifier, boolean remettre, boolean confirmer) {
    }

    /** {@code signatureDossier} : donnée en cas de doute, à ceux qui vérifient. */
    public record Recu(String signataire, boolean avecCompte, boolean exterieur, byte[] image, boolean aVerifier, String motifDoute,
                       byte[] signatureDossier, String beneficiaire, String contenu, String remisPar, Instant signeLe) {
    }

    private record Signataire(String nom, Long agentId, Long utilisateurId, byte[] image) {
    }

    /** État de plusieurs remises ; celles que l'agent connecté ne peut pas voir sont omises. */
    @Transactional(readOnly = true)
    public List<Etat> etats(String objet, List<Long> ids) {
        RemisesASigner source = source(objet);
        return ids.stream().distinct().limit(200).map(id -> source.trouver(id).filter(this::visible).map(r -> etat(objet, id, r)))
                .flatMap(Optional::stream).toList();
    }

    @Transactional(readOnly = true)
    public Recu lire(String objet, Long id) {
        Remise r = source(objet).trouver(id).orElseThrow(ReceptionService::introuvable);
        boolean verifie = r.remettre() || r.consulter() || r.directeurs().contains(moi());
        return jdbc.sql("SELECT * FROM rh.reception_signee WHERE objet = ? AND objet_id = ?").params(objet, id).query((l, n) -> {
            Long signataire = l.getObject("utilisateur_id", Long.class);
            Long agentId = l.getObject("agent_id", Long.class);
            if (!verifie && !r.destinataire() && !moi().equals(signataire)
                    && !(agentId != null && agentId.equals(monDossier()))) {
                throw introuvable();
            }
            boolean aVerifier = ComparaisonSignature.A_VERIFIER.name().equals(l.getString("comparaison"));
            byte[] dossier = aVerifier && verifie
                    ? signatures.parId(l.getObject("signature_rh_id", Long.class)).map(Signature::image).orElse(null) : null;
            return new Recu(l.getString("signataire"), signataire != null, agentId == null && signataire == null, l.getBytes("image"),
                    aVerifier, l.getString("motif_doute"), dossier, l.getString("beneficiaire"), l.getString("contenu"),
                    l.getString("remis_par"), l.getTimestamp("signe_le").toInstant());
        }).optional().orElseThrow(ReceptionService::introuvable);
    }

    /** Agents en activité à qui l'on peut remettre ; seulement pour celui qui remet. */
    @Transactional(readOnly = true)
    public List<Agent> agents(String objet, Long id, String texte) {
        exigerRemise(objet, id);
        String motif = texte == null || texte.isBlank() ? null : "%" + texte.trim().toLowerCase() + "%";
        return agents.rechercher(true, List.of(-1L), List.of(StatutAgent.ACTIF), null, motif, PageRequest.of(0, 20)).getContent();
    }

    /** Signature du dossier et photo de la personne, pour celui qui lui remet. */
    @Transactional
    public Modele modele(String objet, Long id, Long agentId) {
        return signatures.modele(agentActif(agentId), exigerRemise(objet, id).module());
    }

    /** À vérifier avant de demander un mot de passe : l'agent connecté gère cette remise, et elle reste à signer. */
    @Transactional(readOnly = true)
    public Remise exigerRemise(String objet, Long id) {
        Remise r = aSigner(objet, id);
        if (!r.remettre()) {
            throw ErreurMetier.interdit("Seule la personne qui remet peut faire signer la réception.");
        }
        return r;
    }

    /** À vérifier avant de demander un mot de passe : la remise est bien pour l'agent connecté. */
    @Transactional(readOnly = true)
    public Remise exigerReception(String objet, Long id) {
        Remise r = aSigner(objet, id);
        if (moi().equals(r.remisParId())) {
            throw soiMeme();
        }
        if (!r.destinataire()) {
            throw ErreurMetier.interdit("Cette remise ne vous est pas destinée.");
        }
        return r;
    }

    /** La personne signe sur l'écran de celle qui lui remet. */
    @Transactional
    public void signerALEcran(String objet, Long id, Saisie s) {
        Remise r = exigerRemise(objet, id);
        byte[] image = ImageSignature.lire(s.image(), "La personne qui reçoit doit signer dans le cadre.");
        Agent agent = s.agentId() == null ? null : agentActif(s.agentId());
        if (agent != null && agent.getUtilisateurId() != null
                && (agent.getUtilisateurId().equals(moi()) || agent.getUtilisateurId().equals(r.remisParId()))) {
            throw soiMeme();
        }
        if (agent == null && (s.nom() == null || s.nom().isBlank())) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Indiquez le nom de la personne qui reçoit.");
        }
        String nom = court(agent == null ? s.nom().strip() : agent.getNomComplet());
        Long agentId = agent == null ? null : agent.getId();
        Verdict v = signatures.verdict(agentId, s.signatureRhId(), s.comparaison(), s.motif());
        String remisPar = enregistrer(objet, id, r, new Signataire(nom, agentId, null, image), v, moi());
        if (v.aVerifier()) {
            notifications.notifierTous(r.directeurs(), r.module(), "SIGNATURE_A_VERIFIER", "Signature à vérifier : " + nom,
                    r.contenu() + ". Remis par " + remisPar + " malgré un doute sur la signature : " + v.motif(), lien(objet, id));
        }
        // La personne nommée apprend qu'on a signé en son nom : elle peut réagir si ce n'est pas elle.
        if (agent != null && agent.getUtilisateurId() != null) {
            notifications.notifier(agent.getUtilisateurId(), r.module(), "RECEPTION_SIGNEE", "Réception signée en votre nom",
                    r.contenu() + ". Remis par " + remisPar + ". Si ce n'est pas vous, prévenez cette personne ou votre directeur.",
                    lien(objet, id));
        }
    }

    /** La personne a prouvé son identité avec son propre compte, sur l'écran de celle qui lui remet. */
    @Transactional
    public void signerAvecSonCompte(String objet, Long id, Long signataireId) {
        Remise r = exigerRemise(objet, id);
        if (signataireId.equals(moi()) || signataireId.equals(r.remisParId())) {
            throw soiMeme();
        }
        avecCompte(objet, id, r, signataireId, moi());
    }

    /** La personne confirme depuis sa propre session. */
    @Transactional
    public void confirmer(String objet, Long id) {
        Remise r = exigerReception(objet, id);
        avecCompte(objet, id, r, moi(), r.remisParId());
    }

    // Outils -------------------------------------------------------------------------------------

    /** SIGA appose la signature du dossier, s'il y en a une. */
    private void avecCompte(String objet, Long id, Remise r, Long utilisateurId, Long remisParId) {
        Long agentId = agents.findByUtilisateurId(utilisateurId).map(Agent::getId).orElse(null);
        Signature s = signatures.courante(agentId).orElse(null);
        enregistrer(objet, id, r, new Signataire(nomDuCompte(utilisateurId), agentId, utilisateurId, s == null ? null : s.image()),
                new Verdict(s == null ? null : s.id(), null, null), remisParId);
    }

    /** Fige le reçu ; la contrainte d'unicité départage deux signatures simultanées. */
    private String enregistrer(String objet, Long id, Remise r, Signataire s, Verdict v, Long remisParId) {
        String remisPar = remisParId == null ? "Gestionnaire" : nomDuCompte(remisParId);
        String beneficiaire = r.beneficiaire().length() <= 300 ? r.beneficiaire() : r.beneficiaire().substring(0, 300);
        int n = jdbc.sql("""
                        INSERT INTO rh.reception_signee (objet, objet_id, signataire, agent_id, utilisateur_id, image, signature_rh_id,
                          comparaison, motif_doute, beneficiaire, contenu, remis_par, remis_par_id, signe_le)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (objet, objet_id) DO NOTHING""")
                .params(java.util.Arrays.asList(objet, id, s.nom(), s.agentId(), s.utilisateurId(), s.image(), v.signatureId(),
                        v.comparaison() == null ? null : v.comparaison().name(), v.motif(), beneficiaire, r.contenu(), remisPar, remisParId,
                        Timestamp.from(horloge.instant())))
                .update();
        if (n == 0) {
            throw dejaSignee();
        }
        Map<String, Object> trace = new TreeMap<>(Map.of("signataire", s.nom(), "contenu", r.contenu(), "remis_par", remisPar,
                "preuve", s.utilisateurId() != null ? "compte" : "signature à l'écran"));
        if (v.comparaison() != null) {
            trace.put("comparaison", v.comparaison().name());
        }
        if (v.motif() != null) {
            trace.put("motif_doute", v.motif());
        }
        audit.enregistrer(EvenementAudit.de(r.module(), ActionAudit.CREATION, "Réception signée par " + s.nom() + " : " + r.contenu())
                .entite(objet, id).apres(trace).construire());
        return remisPar;
    }

    private Etat etat(String objet, Long id, Remise r) {
        List<String> comparaisons = jdbc.sql("SELECT coalesce(comparaison, '') FROM rh.reception_signee WHERE objet = ? AND objet_id = ?")
                .params(objet, id).query(String.class).list();
        boolean signee = !comparaisons.isEmpty();
        boolean aSigner = !signee && r.enCours();
        return new Etat(id, r.beneficiaire(), r.contenu(), r.agentId(),
                r.agentId() == null ? null : agents.findById(r.agentId()).map(Agent::getNomComplet).orElse(null), aSigner, signee,
                comparaisons.contains(ComparaisonSignature.A_VERIFIER.name()), aSigner && r.remettre(),
                aSigner && r.destinataire() && !moi().equals(r.remisParId()));
    }

    private boolean visible(Remise r) {
        return r.remettre() || r.destinataire() || r.consulter() || r.directeurs().contains(moi());
    }

    private Remise aSigner(String objet, Long id) {
        Remise r = source(objet).trouver(id).filter(this::visible).orElseThrow(ReceptionService::introuvable);
        if (jdbc.sql("SELECT count(*) FROM rh.reception_signee WHERE objet = ? AND objet_id = ?").params(objet, id).query(Long.class).single() > 0) {
            throw dejaSignee();
        }
        if (!r.enCours()) {
            throw new ErreurMetier("RIEN_A_SIGNER", "Il n'y a plus de réception à signer.");
        }
        return r;
    }

    private RemisesASigner source(String objet) {
        RemisesASigner s = sources.get(objet);
        if (s == null) {
            throw introuvable();
        }
        return s;
    }

    private Agent agentActif(Long id) {
        return Optional.ofNullable(id).flatMap(agents::findById).filter(a -> a.getStatut() == StatutAgent.ACTIF)
                .orElseThrow(() -> new ErreurMetier("AGENT_INCONNU", "Choisissez un agent en activité."));
    }

    private String nomDuCompte(Long id) {
        return court(utilisateurs.findById(id).map(Utilisateur::getNomComplet).orElse("Compte supprimé"));
    }

    private Long monDossier() {
        return agents.findByUtilisateurId(moi()).map(Agent::getId).orElse(null);
    }

    private static Long moi() {
        return Objects.requireNonNull(DossierService.connecte()).id();
    }

    private static String lien(String objet, Long id) {
        return "/receptions/" + objet + "/" + id;
    }

    private static String court(String nom) {
        return nom.length() <= 150 ? nom : nom.substring(0, 150);
    }

    private static ErreurMetier soiMeme() {
        return ErreurMetier.interdit("Celui qui remet ne signe pas la réception.");
    }

    private static ErreurMetier dejaSignee() {
        return new ErreurMetier("DEJA_SIGNEE", "Cette réception est déjà signée.");
    }

    private static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Remise introuvable.");
    }
}
