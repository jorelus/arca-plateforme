import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import MagasinCourant from './MagasinCourant.tsx'
import {
  LIBELLES_STATUT_INVENTAIRE,
  type InventaireDetail,
  type InventaireResume,
  type MagasinVue,
  type NatureInventaire,
} from './types.ts'

/** Inventaires du magasin (STK-05) et reprise de l'inventaire initial (STK-06). */
export default function PageInventaires() {
  return <MagasinCourant>{(m) => <Inventaires magasin={m} />}</MagasinCourant>
}

/** Inventaires du magasin ; un seul peut être en cours. */
function Inventaires({ magasin }: { magasin: MagasinVue }) {
  const { aPermission } = useAuth()
  const { donnees, erreur } = useDonnees<InventaireResume[]>(`/api/stock/magasins/${magasin.id}/inventaires`)
  const [ouverture, setOuverture] = useState(false)
  const enCours = donnees?.find((i) => i.statut === 'EN_COURS')

  return (
    <section>
      <div className="titre-page">
        <h1>Inventaires — {magasin.libelle}</h1>
        {aPermission('STOCK_GERER') && donnees && !enCours && (
          <button onClick={() => setOuverture(true)}>Ouvrir un inventaire</button>
        )}
      </div>
      {enCours && (
        <p className="alerte alerte-info">
          Un inventaire est en cours : les entrées et les sorties du magasin sont suspendues jusqu'à sa validation.{' '}
          <Link to={`/stock/inventaires/${enCours.id}`}>Continuer le comptage</Link>
        </p>
      )}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && donnees.length === 0 && <p className="discret">Aucun inventaire pour l'instant.</p>}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>N°</th>
              <th>Nature</th>
              <th>Ouvert le</th>
              <th>Clos le</th>
              <th>État</th>
            </tr>
          </thead>
          <tbody>
            {donnees.map((i) => (
              <tr key={i.id}>
                <td><Link to={`/stock/inventaires/${i.id}`}>n° {i.id}</Link></td>
                <td>{i.nature === 'REPRISE' ? 'Reprise initiale' : 'Périodique'}</td>
                <td>{dateHeureFr(i.ouvertLe)}</td>
                <td>{dateHeureFr(i.closLe)}</td>
                <td>{LIBELLES_STATUT_INVENTAIRE[i.statut]}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {ouverture && <Ouverture magasin={magasin} onFermer={() => setOuverture(false)} />}
    </section>
  )
}

/** Ouverture d'un inventaire, puis passage à la page de comptage. */
function Ouverture({ magasin, onFermer }: { magasin: MagasinVue; onFermer: () => void }) {
  const navigate = useNavigate()
  const [nature, setNature] = useState<NatureInventaire>('PERIODIQUE')
  const [observations, setObservations] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      const inv = await api.post<InventaireDetail>(`/api/stock/magasins/${magasin.id}/inventaires`, { nature, observations })
      navigate(`/stock/inventaires/${inv.inventaire.id}`)
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre="Ouvrir un inventaire" onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <label className="case">
          <input type="radio" name="nature" checked={nature === 'PERIODIQUE'} onChange={() => setNature('PERIODIQUE')} />
          Inventaire périodique : chaque article est compté, chaque écart justifié.
        </label>
        <label className="case">
          <input type="radio" name="nature" checked={nature === 'REPRISE'} onChange={() => setNature('REPRISE')} />
          Reprise de l'inventaire initial, avant la mise en service (magasin sans aucun mouvement).
        </label>
        <label>
          Observations
          <input value={observations} onChange={(e) => setObservations(e.target.value)} />
        </label>
        <p className="aide">Pendant l'inventaire, les entrées et les sorties du magasin sont suspendues.</p>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Ouvrir</button>
        </div>
      </form>
    </Dialogue>
  )
}
