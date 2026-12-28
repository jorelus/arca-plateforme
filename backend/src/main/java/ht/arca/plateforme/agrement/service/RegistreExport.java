package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.domaine.Certificat;
import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Export du registre des certificats en CSV (CER-09) : « ; », UTF-8 avec BOM, pour Excel. */
@Service
public class RegistreExport {

    static final int MAX_LIGNES = 50_000;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CertificatService certificats;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;

    public RegistreExport(CertificatService certificats, CloisonnementService cloisonnement, JournalAudit audit) {
        this.certificats = certificats;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
    }

    /** Exporte le registre filtré en CSV (points-virgules, marque UTF-8 pour Excel). */
    @Transactional
    public String exporter(CertificatService.Criteres criteres) {
        if (cloisonnement.perimetre(PermissionsAgrement.REGISTRE_EXPORTER).estVide()) {
            throw ErreurMetier.interdit("Vous n'avez pas la permission d'exporter le registre.");
        }
        Page<Certificat> page = certificats.chercher(criteres,
                PageRequest.of(0, MAX_LIGNES, Sort.by(Sort.Order.asc("annee"), Sort.Order.asc("rang"))));
        StringBuilder sb = new StringBuilder("﻿");
        sb.append("Numéro;Date d'émission;Compagnie;Type;Statut;Signataire;Motif d'annulation\r\n");
        for (Certificat c : page.getContent()) {
            sb.append(champ(c.getNumero())).append(';')
                    .append(DATE.format(c.getDateEmission())).append(';')
                    .append(champ(c.getRaisonSociale())).append(';')
                    .append(champ(c.getType().getLibelle())).append(';')
                    .append(c.getStatut()).append(';')
                    .append(champ(c.getSignataireNom())).append(';')
                    .append(champ(c.getMotifAnnulation())).append("\r\n");
        }
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.EXPORT,
                        "Export du registre des certificats (" + page.getNumberOfElements() + " lignes)")
                .entite("registre_certificats", null)
                .apres(Map.of("lignes", page.getNumberOfElements(), "total", page.getTotalElements()))
                .construire());
        return sb.toString();
    }

    /** Protège un champ CSV : guillemets, et formules neutralisées (=, +, -, @). */
    static String champ(String s) {
        if (s == null) {
            return "";
        }
        String v = s;
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
