/** Recherche d'un agent au-dessus d'une liste : à placer dans un bloc « filtres », jamais dans un formulaire. */
export default function RechercheAgent({
  valeur,
  onChange,
  indication = 'Nom ou matricule',
}: {
  valeur: string
  onChange: (v: string) => void
  /** Ce que l'on peut taper, affiché dans le champ vide. */
  indication?: string
}) {
  return (
    <label>
      Rechercher un agent
      <input type="search" placeholder={indication} value={valeur} onChange={(e) => onChange(e.target.value)} />
    </label>
  )
}
