/** Mot de passe provisoire montré une seule fois à l'administrateur, qui le remet à l'agent (SOC-02). */
export default function MotDePasseAffiche({
  titre,
  motDePasse,
  onFermer,
}: {
  titre: string
  motDePasse: string
  onFermer: () => void
}) {
  return (
    <div className="alerte alerte-info" role="status">
      <strong>{titre}</strong>
      <p>
        Mot de passe provisoire : <code className="mot-de-passe">{motDePasse}</code>
      </p>
      <p className="aide">
        Remettez-le à l'agent. Il ne sera plus affiché ; l'agent devra le changer à sa première connexion.
      </p>
      <button className="secondaire" onClick={onFermer}>
        J'ai noté le mot de passe
      </button>
    </div>
  )
}
