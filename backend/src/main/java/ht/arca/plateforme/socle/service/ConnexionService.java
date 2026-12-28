package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.commun.securite.Chiffreur;
import ht.arca.plateforme.commun.securite.Totp;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.SourceAuth;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Connexion par comptes locaux (D-05, processus 4.2) : mot de passe, verrouillage temporaire
 * après plusieurs échecs (SOC-03), mot de passe provisoire à changer (RG-03) et code à
 * 6 chiffres pour les rôles qui l'exigent (D-18).
 */
@Service
public class ConnexionService {

    static final String MESSAGE_ECHEC = "Identifiant ou mot de passe incorrect.";

    private final UtilisateurDepot utilisateurs;
    private final PasswordEncoder encodeur;
    private final PolitiqueMotDePasse politique;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final Chiffreur chiffreur;
    private final ParametresSecurite parametres;
    private final AppareilsDeConfiance appareils;
    private final Clock horloge;
    /** Empreinte factice : le temps de réponse ne révèle pas si un identifiant existe. */
    private final String empreinteFactice;

    public ConnexionService(UtilisateurDepot utilisateurs, PasswordEncoder encodeur, PolitiqueMotDePasse politique,
                            DroitsService droits, JournalAudit audit, Chiffreur chiffreur,
                            ParametresSecurite parametres, AppareilsDeConfiance appareils, Clock horloge) {
        this.utilisateurs = utilisateurs;
        this.encodeur = encodeur;
        this.politique = politique;
        this.droits = droits;
        this.audit = audit;
        this.chiffreur = chiffreur;
        this.parametres = parametres;
        this.appareils = appareils;
        this.horloge = horloge;
        this.empreinteFactice = encodeur.encode("mot-de-passe-factice-0");
    }

    /** Première étape : identifiant et mot de passe. */
    @Transactional(noRollbackFor = ErreurMetier.class)
    public ConnexionEnCours verifierMotDePasse(String identifiant, String motDePasse) {
        return verifierMotDePasse(identifiant, motDePasse, null);
    }

    /**
     * @param jetonAppareil cookie « appareil de confiance », s'il existe : valable, il dispense du
     *                      code de double authentification (jamais du mot de passe)
     */
    @Transactional(noRollbackFor = ErreurMetier.class)
    public ConnexionEnCours verifierMotDePasse(String identifiant, String motDePasse, String jetonAppareil) {
        Instant maintenant = horloge.instant();
        Optional<Utilisateur> trouve = utilisateurs.trouverParIdentifiant(identifiant == null ? "" : identifiant.trim());
        if (trouve.isEmpty()) {
            encodeur.matches(motDePasse == null ? "" : motDePasse, empreinteFactice);
            tracerEchec(null, identifiant, "Identifiant inconnu");
            throw echecAuthentification(MESSAGE_ECHEC);
        }
        Utilisateur u = trouve.get();

        if (u.estVerrouille(maintenant)) {
            tracerEchec(u, identifiant, "Compte verrouillé temporairement");
            throw echecAuthentification("Compte verrouillé temporairement après plusieurs échecs. "
                    + "Réessayez plus tard ou contactez l'administrateur.");
        }
        if (u.getSourceAuth() == SourceAuth.AD) {
            tracerEchec(u, identifiant, "Connexion Active Directory pas encore disponible");
            throw echecAuthentification("La connexion par Active Directory n'est pas encore disponible.");
        }
        if (motDePasse == null || !encodeur.matches(motDePasse, u.getMotDePasseHash())) {
            compterEchec(u, maintenant);
            tracerEchec(u, identifiant, "Mot de passe incorrect");
            throw echecAuthentification(MESSAGE_ECHEC);
        }
        if (u.getStatut() != StatutUtilisateur.ACTIF) {
            tracerEchec(u, identifiant, "Compte " + u.getStatut().name().toLowerCase());
            throw echecAuthentification("Ce compte n'est pas actif. Contactez l'administrateur de la plateforme.");
        }

        u.setTentativesEchouees(0);
        u.setVerrouilleJusqua(null);

        boolean exige2fa = droits.exige2fa(u.getId());
        List<EtapeConnexion> etapes = new ArrayList<>();
        boolean reconnu = exige2fa && u.isTotpActif() && appareils.reconnait(jetonAppareil, u);
        if (exige2fa && u.isTotpActif() && !reconnu) {
            etapes.add(EtapeConnexion.TOTP_A_SAISIR);
        }
        if (u.isDoitChangerMotDePasse()) {
            etapes.add(EtapeConnexion.MOT_DE_PASSE_A_CHANGER);
        }
        if (exige2fa && !u.isTotpActif()) {
            etapes.add(EtapeConnexion.TOTP_A_CONFIGURER);
        }
        ConnexionEnCours connexion = new ConnexionEnCours(u.getId(), u.getIdentifiant(), etapes);
        connexion.setAppareilDeConfiance(reconnu);
        return connexion;
    }

    /** Jeton « appareil de confiance » après un code correct ; vide si la fonction est désactivée. */
    @Transactional(readOnly = true)
    public java.util.Optional<String> jetonAppareil(ConnexionEnCours connexion) {
        return appareils.actif() ? java.util.Optional.of(appareils.emettre(charger(connexion.utilisateurId())))
                : java.util.Optional.empty();
    }

    /** Étape TOTP_A_SAISIR : code de l'application d'authentification. */
    @Transactional(noRollbackFor = ErreurMetier.class)
    public void verifierCodeTotp(ConnexionEnCours connexion, String code) {
        exigerEtape(connexion, EtapeConnexion.TOTP_A_SAISIR);
        Utilisateur u = charger(connexion.utilisateurId());
        Instant maintenant = horloge.instant();
        if (u.estVerrouille(maintenant)) {
            throw echecAuthentification("Compte verrouillé temporairement après plusieurs échecs.");
        }
        OptionalLong pas = Totp.verifier(chiffreur.dechiffrer(u.getTotpSecretChiffre()), code, maintenant);
        // Un code déjà utilisé est refusé (anti-rejeu).
        if (pas.isEmpty() || (u.getTotpDernierPas() != null && pas.getAsLong() <= u.getTotpDernierPas())) {
            compterEchec(u, maintenant);
            tracerEchec(u, u.getIdentifiant(), "Code de double authentification incorrect");
            throw echecAuthentification("Code incorrect ou déjà utilisé.");
        }
        u.setTotpDernierPas(pas.getAsLong());
        u.setTentativesEchouees(0);
        connexion.franchir(EtapeConnexion.TOTP_A_SAISIR);
    }

    /** Étape TOTP_A_CONFIGURER, 1re partie : un secret, gardé en session jusqu'à confirmation. */
    public ConfigurationTotp preparerTotp(ConnexionEnCours connexion) {
        exigerEtape(connexion, EtapeConnexion.TOTP_A_CONFIGURER);
        // Même secret si l'écran est rechargé : le code QR déjà scanné reste valable.
        String secret = connexion.secretTotpProvisoire();
        if (secret == null) {
            secret = Totp.nouveauSecret();
            connexion.setSecretTotpProvisoire(secret);
        }
        return new ConfigurationTotp(secret,
                Totp.uriConfiguration(parametres.emetteurTotp(), connexion.identifiant(), secret));
    }

    /** Étape TOTP_A_CONFIGURER, 2e partie : le premier code prouve que l'application est bien réglée. */
    @Transactional
    public void activerTotp(ConnexionEnCours connexion, String code) {
        exigerEtape(connexion, EtapeConnexion.TOTP_A_CONFIGURER);
        String secret = connexion.secretTotpProvisoire();
        if (secret == null) {
            throw new ErreurMetier("TOTP_NON_PREPARE", "Affichez d'abord le code QR à scanner.");
        }
        OptionalLong pas = Totp.verifier(secret, code, horloge.instant());
        if (pas.isEmpty()) {
            throw new ErreurMetier("TOTP_INCORRECT",
                    "Code incorrect. Vérifiez l'heure du téléphone et saisissez le code affiché.");
        }
        Utilisateur u = charger(connexion.utilisateurId());
        u.setTotpSecretChiffre(chiffreur.chiffrer(secret));
        u.setTotpActif(true);
        u.setTotpDernierPas(pas.getAsLong());
        connexion.setSecretTotpProvisoire(null);
        connexion.franchir(EtapeConnexion.TOTP_A_CONFIGURER);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Activation de la double authentification de " + u.getIdentifiant())
                .entite("utilisateur", u.getId())
                .auteur(u.getId(), u.getIdentifiant())
                .apres(java.util.Map.of("totp_actif", true))
                .construire());
    }

    /** Étape MOT_DE_PASSE_A_CHANGER : le mot de passe a déjà été vérifié dans cette connexion. */
    @Transactional
    public void remplacerMotDePasseProvisoire(ConnexionEnCours connexion, String nouveau) {
        exigerEtape(connexion, EtapeConnexion.MOT_DE_PASSE_A_CHANGER);
        Utilisateur u = charger(connexion.utilisateurId());
        definirMotDePasse(u, nouveau);
        connexion.franchir(EtapeConnexion.MOT_DE_PASSE_A_CHANGER);
    }

    /**
     * Changement volontaire par un utilisateur connecté (SOC-13). Le mot de passe actuel n'est pas
     * redemandé (choix d'Orelus, 28 déc. 2026) : la session ouverte suffit.
     */
    @Transactional
    public void changerMotDePasse(Long utilisateurId, String nouveau) {
        definirMotDePasse(charger(utilisateurId), nouveau);
    }

    /** Enregistre un nouveau mot de passe, conforme à la politique et différent de l'actuel. */
    private void definirMotDePasse(Utilisateur u, String nouveau) {
        if (u.getSourceAuth() != SourceAuth.LOCAL) {
            throw new ErreurMetier("COMPTE_AD", "Le mot de passe de ce compte se change dans Active Directory.");
        }
        politique.verifier(nouveau, u.getIdentifiant());
        if (encodeur.matches(nouveau, u.getMotDePasseHash())) {
            throw new ErreurMetier("MDP_IDENTIQUE", "Le nouveau mot de passe doit être différent de l'actuel.");
        }
        u.setMotDePasseHash(encodeur.encode(nouveau));
        u.setDoitChangerMotDePasse(false);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Changement du mot de passe de " + u.getIdentifiant())
                .entite("utilisateur", u.getId())
                .auteur(u.getId(), u.getIdentifiant())
                .construire());
    }

    /** Toutes les étapes sont franchies : la connexion est inscrite au journal. */
    @Transactional
    public UtilisateurConnecte finaliser(ConnexionEnCours connexion) {
        if (!connexion.estComplete()) {
            throw new ErreurMetier("CONNEXION_INCOMPLETE", "La connexion n'est pas terminée.", HttpStatus.UNAUTHORIZED);
        }
        Utilisateur u = charger(connexion.utilisateurId());
        u.setDerniereConnexion(horloge.instant());
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.CONNEXION, "Connexion de " + u.getIdentifiant()
                        + (connexion.appareilDeConfiance() ? " (appareil de confiance : code non demandé)" : ""))
                .entite("utilisateur", u.getId())
                .auteur(u.getId(), u.getIdentifiant())
                .construire());
        return droits.charger(u);
    }

    /** Inscrit la déconnexion au journal d'audit. */
    @Transactional
    public void tracerDeconnexion(UtilisateurConnecte u) {
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.DECONNEXION, "Déconnexion de " + u.identifiant())
                .entite("utilisateur", u.id())
                .auteur(u.id(), u.identifiant())
                .construire());
    }

    /**
     * Confirmation d'identité pour une signature électronique (avis de congé…) : le mot de passe, ou le
     * code de double authentification si elle est active. Un échec compte comme un échec de connexion
     * (verrouillage après plusieurs échecs) et est tracé au journal.
     */
    @Transactional(noRollbackFor = ErreurMetier.class)
    public void confirmerIdentite(Long utilisateurId, String secret) {
        if (secret == null || secret.isBlank()) {
            throw new ErreurMetier("SIGNATURE_OBLIGATOIRE",
                    "Signez avec votre mot de passe ou votre code de double authentification.");
        }
        Utilisateur u = charger(utilisateurId);
        Instant maintenant = horloge.instant();
        if (u.estVerrouille(maintenant)) {
            throw new ErreurMetier("COMPTE_VERROUILLE", "Compte verrouillé temporairement après plusieurs échecs.");
        }
        String s = secret.trim();
        boolean valide;
        if (u.isTotpActif() && s.matches("\\d{6}")) {
            OptionalLong pas = Totp.verifier(chiffreur.dechiffrer(u.getTotpSecretChiffre()), s, maintenant);
            valide = pas.isPresent() && (u.getTotpDernierPas() == null || pas.getAsLong() > u.getTotpDernierPas());
            if (valide) {
                u.setTotpDernierPas(pas.getAsLong());
            }
        } else {
            valide = encodeur.matches(secret, u.getMotDePasseHash());
        }
        if (!valide) {
            compterEchec(u, maintenant);
            tracerEchec(u, u.getIdentifiant(), "Signature électronique refusée");
            throw new ErreurMetier("SIGNATURE_INVALIDE",
                    "Mot de passe ou code incorrect : votre signature n'a pas été enregistrée.");
        }
        u.setTentativesEchouees(0);
    }

    /**
     * Une personne signe avec son propre compte sur l'écran d'une autre (réception de bons, Orelus, 28 déc. 2026).
     * Mêmes contrôles qu'à la connexion, mais aucune session n'est ouverte ; le code est exigé en plus du mot de passe
     * dès que le compte a la double authentification, et un mot de passe provisoire, connu d'un autre, ne signe pas.
     *
     * @return le compte de la personne
     */
    @Transactional(noRollbackFor = ErreurMetier.class)
    public Long confirmerIdentite(String identifiant, String motDePasse, String code) {
        ErreurMetier echec = new ErreurMetier("SIGNATURE_INVALIDE", "Identifiant, mot de passe ou code incorrect : la réception n'est pas signée.");
        Instant maintenant = horloge.instant();
        String saisi = identifiant == null ? "" : identifiant.trim();
        Utilisateur u = utilisateurs.trouverParIdentifiant(saisi).orElse(null);
        if (u == null) {
            // Même durée qu'avec un vrai compte : la réponse ne dit pas quels identifiants existent.
            encodeur.matches(motDePasse == null ? "" : motDePasse, empreinteFactice);
            tracerEchec(null, saisi, "Signature électronique, identifiant inconnu");
            throw echec;
        }
        if (u.estVerrouille(maintenant)) {
            throw new ErreurMetier("COMPTE_VERROUILLE", "Compte verrouillé temporairement après plusieurs échecs.");
        }
        if (motDePasse == null || u.getMotDePasseHash() == null || !encodeur.matches(motDePasse, u.getMotDePasseHash())) {
            compterEchec(u, maintenant);
            tracerEchec(u, saisi, "Signature électronique refusée");
            throw echec;
        }
        if (u.getStatut() != StatutUtilisateur.ACTIF) {
            tracerEchec(u, saisi, "Signature électronique, compte " + u.getStatut().name().toLowerCase());
            throw new ErreurMetier("COMPTE_INACTIF", "Ce compte n'est pas actif. Contactez l'administrateur de la plateforme.");
        }
        if (u.isDoitChangerMotDePasse()) {
            throw new ErreurMetier("MOT_DE_PASSE_PROVISOIRE",
                    "Ce mot de passe est provisoire : connectez-vous d'abord pour le changer, ou signez à l'écran.");
        }
        if (u.isTotpActif()) {
            if (code == null || code.isBlank()) {
                throw new ErreurMetier("CODE_REQUIS", "Saisissez aussi le code à 6 chiffres de votre application d'authentification.");
            }
            OptionalLong pas = Totp.verifier(chiffreur.dechiffrer(u.getTotpSecretChiffre()), code.trim(), maintenant);
            if (pas.isEmpty() || (u.getTotpDernierPas() != null && pas.getAsLong() <= u.getTotpDernierPas())) {
                compterEchec(u, maintenant);
                tracerEchec(u, saisi, "Signature électronique, code incorrect");
                throw echec;
            }
            u.setTotpDernierPas(pas.getAsLong());
        }
        u.setTentativesEchouees(0);
        return u.getId();
    }

    /** Compte un échec de connexion et verrouille le compte pour un temps quand le maximum est atteint. */
    private void compterEchec(Utilisateur u, Instant maintenant) {
        int echecs = u.getTentativesEchouees() + 1;
        u.setTentativesEchouees(echecs);
        if (echecs >= parametres.tentativesMax()) {
            u.setVerrouilleJusqua(maintenant.plus(parametres.dureeVerrouillage()));
            u.setTentativesEchouees(0);
        }
    }

    /** Trace un échec de connexion, même quand l'identifiant saisi ne correspond à aucun compte. */
    private void tracerEchec(Utilisateur u, String identifiantSaisi, String motif) {
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.ECHEC_CONNEXION, "Échec de connexion : " + motif)
                .entite("utilisateur", u == null ? null : u.getId())
                .auteur(u == null ? null : u.getId(), identifiantSaisi == null ? "" : identifiantSaisi)
                .echec()
                .construire());
    }

    private Utilisateur charger(Long id) {
        return utilisateurs.findById(id).orElseThrow(() -> echecAuthentification(MESSAGE_ECHEC));
    }

    /** Refuse une étape demandée hors de l'ordre prévu. */
    private static void exigerEtape(ConnexionEnCours connexion, EtapeConnexion attendue) {
        if (connexion == null || connexion.etapeCourante() != attendue) {
            throw new ErreurMetier("ETAPE_INATTENDUE",
                    "Cette étape de connexion n'est pas attendue. Recommencez la connexion.", HttpStatus.UNAUTHORIZED);
        }
    }

    private static ErreurMetier echecAuthentification(String message) {
        return new ErreurMetier("ECHEC_CONNEXION", message, HttpStatus.UNAUTHORIZED);
    }

    /** Secret à saisir à la main et adresse otpauth:// à afficher en code QR. */
    public record ConfigurationTotp(String secret, String uri) {
    }
}
