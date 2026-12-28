import { useState } from 'react'
import { useDonnees } from '../composants/outils.ts'
import type { ArticleVue, PageVue } from './types.ts'

export interface LigneSaisie {
  article: ArticleVue
  quantite: string
  prixUnitaire?: string
}

/** Recherche d'articles actifs du catalogue et saisie des quantités (demande, entrée). */
export default function ChoixArticles({
  lignes,
  onChange,
  avecPrix = false,
}: {
  lignes: LigneSaisie[]
  onChange: (lignes: LigneSaisie[]) => void
  avecPrix?: boolean
}) {
  const [texte, setTexte] = useState('')
  const url = texte.trim().length >= 2
    ? `/api/stock/articles?actif=true&taille=10&q=${encodeURIComponent(texte.trim())}`
    : null
  const { donnees } = useDonnees<PageVue<ArticleVue>>(url)
  const dejaPris = new Set(lignes.map((l) => l.article.id))
  // Modifie la quantité ou le prix d'une ligne.
  const modifier = (i: number, champ: 'quantite' | 'prixUnitaire', valeur: string) =>
    onChange(lignes.map((l, j) => (j === i ? { ...l, [champ]: valeur } : l)))

  return (
    <fieldset>
      <legend>Articles</legend>
      {lignes.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Article</th>
              <th>Quantité</th>
              {avecPrix && <th>Prix unitaire (facultatif)</th>}
              <th />
            </tr>
          </thead>
          <tbody>
            {lignes.map((l, i) => (
              <tr key={l.article.id}>
                <td>
                  {l.article.libelle} <span className="discret">{l.article.code}</span>
                </td>
                <td>
                  <input
                    type="number"
                    min={1}
                    required
                    aria-label={`Quantité de ${l.article.libelle}`}
                    value={l.quantite}
                    onChange={(e) => modifier(i, 'quantite', e.target.value)}
                  />{' '}
                  {l.article.unite}
                </td>
                {avecPrix && (
                  <td>
                    <input
                      type="number"
                      min={0}
                      step="0.01"
                      aria-label={`Prix unitaire de ${l.article.libelle}`}
                      value={l.prixUnitaire ?? ''}
                      onChange={(e) => modifier(i, 'prixUnitaire', e.target.value)}
                    />
                  </td>
                )}
                <td>
                  <button type="button" className="lien" onClick={() => onChange(lignes.filter((_, j) => j !== i))}>
                    Retirer
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <label>
        Ajouter un article
        <input value={texte} onChange={(e) => setTexte(e.target.value)} placeholder="Code ou libellé (2 lettres au moins)" />
      </label>
      {donnees && donnees.elements.length === 0 && <p className="discret">Aucun article trouvé.</p>}
      <ul className="arbre">
        {donnees?.elements
          .filter((a) => !dejaPris.has(a.id))
          .map((a) => (
            <li key={a.id}>
              <button
                type="button"
                className="lien"
                onClick={() => {
                  onChange([...lignes, { article: a, quantite: '1' }])
                  setTexte('')
                }}
              >
                {a.libelle}
              </button>{' '}
              <span className="discret">
                {a.code} · {a.unite}
              </span>
            </li>
          ))}
      </ul>
    </fieldset>
  )
}
