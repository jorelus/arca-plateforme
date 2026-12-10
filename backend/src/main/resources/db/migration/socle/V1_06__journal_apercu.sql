-- Mode « Voir comme cet agent » : début et fin de l'aperçu inscrits au journal d'audit.
ALTER TABLE journal_audit DROP CONSTRAINT journal_audit_action_check;
ALTER TABLE journal_audit ADD CONSTRAINT journal_audit_action_check
    CHECK (action IN ('CONNEXION', 'ECHEC_CONNEXION', 'DECONNEXION', 'CREATION',
                      'MODIFICATION', 'DESACTIVATION', 'ATTRIBUTION_ROLE',
                      'RETRAIT_ROLE', 'CONSULTATION_SENSIBLE', 'EXPORT',
                      'IMPRESSION', 'REIMPRESSION', 'ANNULATION',
                      'DEBUT_APERCU', 'FIN_APERCU'));
