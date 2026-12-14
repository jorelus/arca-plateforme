-- Saisie unique (Orelus, 14 déc.) : la photo du dossier du personnel est aussi celle du compte relié.
-- Rattrapage des dossiers déjà reliés à un compte ; ensuite, la plateforme recopie la photo à chaque changement.
INSERT INTO socle.utilisateur_photo (utilisateur_id, contenu, type_mime, modifiee_le, modifiee_par)
SELECT a.utilisateur_id, p.contenu, p.type_mime, p.modifiee_le, p.modifiee_par
FROM rh.agent_photo p
JOIN rh.agent a ON a.id = p.agent_id
WHERE a.utilisateur_id IS NOT NULL
ON CONFLICT (utilisateur_id) DO UPDATE
SET contenu = EXCLUDED.contenu, type_mime = EXCLUDED.type_mime,
    modifiee_le = EXCLUDED.modifiee_le, modifiee_par = EXCLUDED.modifiee_par;
