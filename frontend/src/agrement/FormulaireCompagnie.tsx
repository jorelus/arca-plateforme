import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { ErreurApi } from '../api/client.ts'
import { aujourdhuiIso, messageErreur, useDonnees } from '../composants/outils.ts'
import type { SaisieCompagnie } from './saisie.ts'
import { LIBELLES_STATUT_COMPAGNIE, type Doublon, type TypeCompagnie } from './types.ts'

/**
 * Champs d'une compagnie, et à la création ceux de la décision d'approbation (RG-09).
 * Un doublon refusé par le serveur (RG-08) affiche les fiches en cause.
 */
export default function FormulaireCompagnie({
  initiale,
  avecApprobation,
  libelleBouton,
  onEnvoyer,
  onAnnuler,
}: {
  initiale: SaisieCompagnie
  avecApprobation: boolean
  libelleBouton: string
  onEnvoyer: (s: SaisieCompagnie, approbation: { reference: string; dateDecision: string; observations: string }) => Promise<void>
  onAnnuler: () => void
}) {
  const { donnees: types } = useDonnees<TypeCompagnie[]>('/api/agrement/types')
  const [s, setS] = useState(initiale)
  const [reference, setReference] = useState('')
  const [dateDecision, setDateDecision] = useState('')
  const [observations, setObservations] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const [doublons, setDoublons] = useState<Doublon[]>([])

  // Champ de texte lié à la saisie.
  const champ = (nom: keyof SaisieCompagnie, libelle: string, max: number, requis = false) => (
    <label>
      {libelle}
      <input
        value={s[nom] as string}
        onChange={(e) => setS({ ...s, [nom]: e.target.value })}
        maxLength={max}
        required={requis}
      />
    </label>
  )

  // Envoie la fiche ; si le serveur trouve des doublons, ils sont affichés sous le formulaire.
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setDoublons([])
    try {
      await onEnvoyer(s, { reference, dateDecision, observations })
    } catch (ex) {
      setErreur(messageErreur(ex))
      if (ex instanceof ErreurApi && ex.code === 'DOUBLON') {
        setDoublons((ex.details.doublons as Doublon[] | undefined) ?? [])
      }
    }
  }

  return (
    <form onSubmit={soumettre}>
      {champ('raisonSociale', 'Raison sociale', 200, true)}
      <div className="grille-2">
        {champ('sigle', 'Sigle', 30)}
        <label>
          Type de compagnie
          <select value={s.typeId} onChange={(e) => setS({ ...s, typeId: e.target.value === '' ? '' : Number(e.target.value) })} required>
            <option value="">— Choisir —</option>
            {types?.filter((t) => t.actif || t.id === s.typeId).map((t) => (
              <option key={t.id} value={t.id}>{t.libelle}</option>
            ))}
          </select>
        </label>
        {champ('identifiantLegal', 'Identifiant légal (NIF…)', 50)}
        {champ('representant', 'Représentant légal', 150)}
        {champ('telephone', 'Téléphone', 50)}
        {champ('courriel', 'Courriel', 150)}
      </div>
      {champ('adresse', 'Adresse du siège', 300)}
      {avecApprobation && (
        <fieldset>
          <legend>Décision d'approbation</legend>
          <p className="aide">L'approbation est décidée hors de la plateforme : saisissez sa référence et sa date.</p>
          <div className="grille-2">
            <label>
              Référence
              <input value={reference} onChange={(e) => setReference(e.target.value)} required maxLength={100} />
            </label>
            <label>
              Date de la décision
              <input type="date" value={dateDecision} max={aujourdhuiIso()} onChange={(e) => setDateDecision(e.target.value)} required />
            </label>
          </div>
          <label>
            Observations
            <input value={observations} onChange={(e) => setObservations(e.target.value)} maxLength={500} />
          </label>
        </fieldset>
      )}
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      {doublons.length > 0 && (
        <ul>
          {doublons.map((d) => (
            <li key={d.id}>
              <Link to={`/agrement/compagnies/${d.id}`}>{d.raisonSociale}</Link> ({d.typeLibelle},{' '}
              {LIBELLES_STATUT_COMPAGNIE[d.statut]}) : {d.motif === 'MEME_NOM' ? 'même nom' : 'même identifiant'}
            </li>
          ))}
        </ul>
      )}
      <div className="actions">
        <button type="button" className="secondaire" onClick={onAnnuler}>Annuler</button>
        <button type="submit">{libelleBouton}</button>
      </div>
    </form>
  )
}
