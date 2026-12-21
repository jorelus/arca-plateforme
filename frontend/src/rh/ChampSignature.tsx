import { ChampMotDePasse } from '../composants/ChampMotDePasse.tsx'

/**
 * Signature électronique (Orelus, 21 déc. 2026) : le signataire confirme avec son mot de passe, ou le
 * code à 6 chiffres de son application d'authentification. SIGA enregistre son nom, sa fonction, la date
 * et l'heure, et un code de vérification imprimé sur la feuille de congé.
 */
export default function ChampSignature({ valeur, onChange }: { valeur: string; onChange: (v: string) => void }) {
  return (
    <div className="champ-signature pleine-largeur">
      <label>
        Signature électronique : votre mot de passe ou votre code à 6 chiffres
        <ChampMotDePasse
          value={valeur}
          required
          autoComplete="current-password"
          onChange={(e) => onChange(e.target.value)}
        />
      </label>
      <p className="aide">
        Elle vaut signature : votre nom, votre fonction, la date et l'heure sont enregistrés et figurent sur la feuille
        de congé, avec un code de vérification.
      </p>
    </div>
  )
}
