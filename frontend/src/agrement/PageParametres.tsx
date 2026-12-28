import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import type { Modele, Parametres, TypeCompagnie } from './types.ts'

/** Paramétrage du module (CER-05, CER-06) : signataire, numérotation, ressemblance, types et modèles. */
export default function PageParametres() {
  return (
    <section>
      <div className="titre-page"><h1>Paramètres des certificats</h1></div>
      <FormulaireParametres />
      <Modeles />
      <Types />
    </section>
  )
}

function FormulaireParametres() {
  const { donnees: p, recharger } = useDonnees<Parametres>('/api/agrement/parametres')
  const [message, setMessage] = useState<string | null>(null)
  return p ? <FormulaireParametresCharge key={p.version} p={p} message={message} setMessage={setMessage} recharger={recharger} /> : null
}

/** Paramètres du module, une fois chargés. */
function FormulaireParametresCharge({ p, message, setMessage, recharger }: {
  p: Parametres
  message: string | null
  setMessage: (m: string | null) => void
  recharger: () => void
}) {
  const [s, setS] = useState({
    signataireNom: p.signataireNom ?? '',
    signataireFonction: p.signataireFonction ?? '',
    seuilSimilarite: String(p.seuilSimilarite),
    formatNumero: p.formatNumero,
  })
  const [erreur, setErreur] = useState<string | null>(null)

  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setMessage(null)
    try {
      await api.put('/api/agrement/parametres', { ...s, seuilSimilarite: Number(s.seuilSimilarite), version: p.version })
      setMessage('Paramètres enregistrés.')
      recharger()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <form onSubmit={enregistrer}>
      <h2>Signataire et numérotation</h2>
      <div className="grille-2">
        <label>
          Nom du signataire
          <input value={s.signataireNom} onChange={(e) => setS({ ...s, signataireNom: e.target.value })} maxLength={150} />
        </label>
        <label>
          Fonction du signataire
          <input value={s.signataireFonction} onChange={(e) => setS({ ...s, signataireFonction: e.target.value })} maxLength={150} />
        </label>
        <label>
          Format du numéro
          <input value={s.formatNumero} onChange={(e) => setS({ ...s, formatNumero: e.target.value })} maxLength={30} required />
          <span className="discret">{'{AAAA}'} année, {'{NNNN}'} rang dans l'année : {'{AAAA}-{NNNN}'} donne 2027-0042.</span>
        </label>
        <label>
          Seuil de ressemblance des noms
          <input type="number" min="0.1" max="1" step="0.05" value={s.seuilSimilarite}
            onChange={(e) => setS({ ...s, seuilSimilarite: e.target.value })} required />
          <span className="discret">Plus il est bas, plus la recherche signale de noms « à vérifier ».</span>
        </label>
      </div>
      {message && <p className="alerte alerte-succes" role="status">{message}</p>}
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      <div className="actions"><button type="submit">Enregistrer</button></div>
    </form>
  )
}

/** Modèles de certificat, un par type de compagnie, avec les champs utilisables dans le texte. */
function Modeles() {
  const { donnees: modeles, recharger } = useDonnees<Modele[]>('/api/agrement/modeles')
  const { donnees: champs } = useDonnees<Record<string, string>>('/api/agrement/modeles/champs')
  const [edition, setEdition] = useState<Modele | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)

  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    if (!edition) return
    setErreur(null)
    try {
      await api.put(`/api/agrement/modeles/${edition.id}`, {
        titre: edition.titre, texte: edition.texte, mentionBas: edition.mentionBas || null, version: edition.version,
      })
      setEdition(null)
      recharger()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <>
      <h2>Modèles de certificat</h2>
      <p className="aide">
        Un modèle par type de compagnie. Un certificat déjà délivré garde le texte avec lequel il a été imprimé.
      </p>
      <table className="tableau">
        <thead><tr><th>Type</th><th>Titre</th><th>Modifié le</th><th></th></tr></thead>
        <tbody>
          {modeles?.filter((m) => m.actif).map((m) => (
            <tr key={m.id}>
              <td>{m.typeLibelle}</td>
              <td>{m.titre}</td>
              <td>{dateHeureFr(m.modifieLe)}</td>
              <td><button className="secondaire" onClick={() => setEdition(m)}>Modifier</button></td>
            </tr>
          ))}
        </tbody>
      </table>
      {edition && (
        <form onSubmit={enregistrer}>
          <h3>Modèle : {edition.typeLibelle}</h3>
          <label>
            Titre
            <input value={edition.titre} onChange={(e) => setEdition({ ...edition, titre: e.target.value })} required maxLength={200} />
          </label>
          <label>
            Texte
            <textarea className="modele" value={edition.texte} onChange={(e) => setEdition({ ...edition, texte: e.target.value })}
              required maxLength={4000} />
          </label>
          {champs && (
            <p className="discret">
              Champs possibles : {Object.entries(champs).map(([c, d]) => `{${c}} (${d})`).join(', ')}. Un passage entre crochets, comme [, représentée par {'{representant}'}], n'est imprimé que si tous ses champs sont remplis.
            </p>
          )}
          <label>
            Mention en bas de page
            <input value={edition.mentionBas ?? ''} onChange={(e) => setEdition({ ...edition, mentionBas: e.target.value })} maxLength={500} />
          </label>
          {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
          <div className="actions">
            <button type="button" className="secondaire" onClick={() => setEdition(null)}>Annuler</button>
            <button type="submit">Enregistrer le modèle</button>
          </div>
        </form>
      )}
    </>
  )
}

/** Types de compagnie : ajout, activation et désactivation. */
function Types() {
  const { donnees: types, recharger } = useDonnees<TypeCompagnie[]>('/api/agrement/types')
  const [code, setCode] = useState('')
  const [libelle, setLibelle] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)

  const creer = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      await api.post('/api/agrement/types', { code, libelle })
      setCode('')
      setLibelle('')
      recharger()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  const basculer = async (t: TypeCompagnie) => {
    setErreur(null)
    try {
      await api.put(`/api/agrement/types/${t.id}`, { code: t.code, libelle: t.libelle, actif: !t.actif, version: t.version })
      recharger()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <>
      <h2>Types de compagnie</h2>
      <table className="tableau">
        <thead><tr><th>Code</th><th>Libellé</th><th>État</th><th></th></tr></thead>
        <tbody>
          {types?.map((t) => (
            <tr key={t.id} className={t.actif ? '' : 'retiree'}>
              <td>{t.code}</td>
              <td>{t.libelle}</td>
              <td>{t.actif ? 'Utilisé' : 'Plus utilisé'}</td>
              <td><button className="secondaire" onClick={() => basculer(t)}>{t.actif ? 'Ne plus utiliser' : 'Réutiliser'}</button></td>
            </tr>
          ))}
        </tbody>
      </table>
      <form onSubmit={creer} className="filtres">
        <label>Code<input value={code} onChange={(e) => setCode(e.target.value)} required maxLength={30} /></label>
        <label>Libellé<input value={libelle} onChange={(e) => setLibelle(e.target.value)} required maxLength={100} /></label>
        <div className="actions"><button type="submit">Ajouter le type</button></div>
      </form>
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
    </>
  )
}
