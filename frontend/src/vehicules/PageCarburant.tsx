import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { BonsGeneratrices, BonsVehicules } from './Bons.tsx'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import { useAccesVehicules } from './acces.ts'
import { Champ, Texte } from './Champs.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { moisFr, nombre, texte } from './formats.ts'
import type { Dotation } from './types.ts'

const ONGLETS = [
  { cle: 'fiches', libelle: 'Fiches des directions et services' },
  { cle: 'vehicules', libelle: 'Bons des véhicules' },
  { cle: 'bons', libelle: 'Bons des génératrices' },
]

/** Carburant : fiches des directions et services, bons des véhicules et bons des génératrices. */
export default function PageCarburant() {
  const [params, setParams] = useSearchParams()
  const onglet = ONGLETS.find((o) => o.cle === params.get('onglet'))?.cle ?? 'fiches'
  return (
    <section>
      <h1>Carburant</h1>
      <div className="barre-actions" role="tablist">
        {ONGLETS.map((o) => (
          <button
            key={o.cle}
            role="tab"
            aria-selected={o.cle === onglet}
            className={o.cle === onglet ? '' : 'secondaire'}
            onClick={() => setParams({ onglet: o.cle })}
          >
            {o.libelle}
          </button>
        ))}
      </div>
      {onglet === 'fiches' && <Dotations />}
      {onglet === 'vehicules' && <BonsVehicules />}
      {onglet === 'bons' && <BonsGeneratrices />}
    </section>
  )
}

function Dotations() {
  const { gerer } = useAccesVehicules()
  const [mois, setMois] = useState(aujourdhuiIso().slice(0, 7))
  const { donnees, erreur, recharger } = useDonnees<Dotation[]>(`/api/vehicules/dotations?mois=${mois}`)
  const [fenetre, setFenetre] = useState<{ dotation?: Dotation; supprimer?: boolean } | null>(null)
  const [message, setMessage] = useState<{ texte: string; erreur: boolean } | null>(null)
  const fait = () => {
    setFenetre(null)
    recharger()
  }
  const reconduire = async () => {
    setMessage(null)
    try {
      const { nombre: n } = await api.post<{ nombre: number }>('/api/vehicules/dotations/reconduction', { mois })
      setMessage({ texte: n === 0 ? 'Toutes les dotations du mois précédent sont déjà reprises.' : `${n} dotation(s) reprise(s).`, erreur: false })
      recharger()
    } catch (ex) {
      setMessage({ texte: messageErreur(ex), erreur: true })
    }
  }
  return (
    <>
      <div className="titre-page">
        <div className="filtres">
          <Champ libelle="Mois" type="month" required valeur={mois} onChange={(m) => m && setMois(m)} />
        </div>
        {gerer && (
          <div className="barre-actions">
            <button className="secondaire" onClick={reconduire}>
              Reprendre le mois précédent
            </button>
            <button onClick={() => setFenetre({})}>Nouvelle dotation</button>
          </div>
        )}
      </div>
      {message && <p className={`alerte ${message.erreur ? 'alerte-erreur' : 'alerte-info'}`}>{message.texte}</p>}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.length === 0 && (
        <div className="etat-vide">
          <strong>Aucune fiche dotée en {moisFr(mois)}.</strong>
        </div>
      )}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Direction ou service</th>
              <th>Fiches</th>
              <th>Remises le</th>
              <th>Reçues par</th>
              <th>Observations</th>
              {gerer && <th />}
            </tr>
          </thead>
          <tbody>
            {donnees.map((d) => (
              <tr key={d.id}>
                <td>{d.direction}</td>
                <td>{d.nombreFiches}</td>
                <td>{d.dateRemise ? dateFr(d.dateRemise) : <span className="pastille pastille-ambre">À remettre</span>}</td>
                <td>{d.recuPar}</td>
                <td>{d.observations}</td>
                {gerer && (
                  <td>
                    <button className="lien" onClick={() => setFenetre({ dotation: d })}>
                      Modifier
                    </button>
                    <button className="lien" onClick={() => setFenetre({ dotation: d, supprimer: true })}>
                      Supprimer
                    </button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th scope="row">Total</th>
              <th colSpan={gerer ? 5 : 4}>{donnees.reduce((s, d) => s + d.nombreFiches, 0)} fiches</th>
            </tr>
          </tfoot>
        </table>
      )}
      {fenetre && !fenetre.supprimer && (
        <DialogueDotation mois={mois} dotation={fenetre.dotation} onFermer={() => setFenetre(null)} onFait={fait} />
      )}
      {fenetre?.supprimer && fenetre.dotation && (
        <DialogueConfirmation
          titre="Confirmer la suppression"
          message={`Supprimer la dotation de ${fenetre.dotation.direction} pour ${moisFr(mois)} ?`}
          bouton="Supprimer"
          url={`/api/vehicules/dotations/${fenetre.dotation.id}`}
          suppression
          onFermer={() => setFenetre(null)}
          onFait={fait}
        />
      )}
    </>
  )
}

function DialogueDotation({ mois, dotation: d, onFermer, onFait }: { mois: string; dotation?: Dotation; onFermer: () => void; onFait: () => void }) {
  const { donnees: entites } = useDonnees<EntiteVue[]>(d ? null : '/api/organigramme')
  const [directionId, setDirectionId] = useState<number | null>(d?.directionId ?? null)
  const [nombreFiches, setNombreFiches] = useState(d ? String(d.nombreFiches) : '')
  const [dateRemise, setDateRemise] = useState(d?.dateRemise ?? '')
  const [recuPar, setRecuPar] = useState(d?.recuPar ?? '')
  const [observations, setObservations] = useState(d?.observations ?? '')
  return (
    <FormulaireDialogue
      titre={d ? `Dotation de ${d.direction}` : 'Nouvelle dotation'}
      icone="carburant"
      teinte="ambre"
      intro={`Fiches de carburant pour ${moisFr(mois)}.`}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          mois,
          directionId,
          nombreFiches: nombre(nombreFiches),
          dateRemise: texte(dateRemise),
          recuPar: texte(recuPar),
          observations: texte(observations),
          version: d?.version,
        }
        await (d ? api.put(`/api/vehicules/dotations/${d.id}`, corps) : api.post('/api/vehicules/dotations', corps))
        onFait()
      }}
    >
      {!d && (
        <ChoixEntite
          libelle="Direction ou service"
          // Le Conseil d'administration ne reçoit pas de dotation (D-55).
          entites={(entites ?? []).filter((e) => e.type !== 'CONSEIL_ADMINISTRATION')}
          valeur={directionId}
          onChange={setDirectionId}
        />
      )}
      <Champ libelle="Nombre de fiches" type="number" min={1} max={10000} required valeur={nombreFiches} onChange={setNombreFiches} />
      <Champ libelle="Remises le" type="date" max={aujourdhuiIso()} valeur={dateRemise} onChange={setDateRemise} />
      <Champ libelle="Reçues par" maxLength={150} valeur={recuPar} onChange={setRecuPar} />
      <Texte libelle="Observations" valeur={observations} onChange={setObservations} />
    </FormulaireDialogue>
  )
}
