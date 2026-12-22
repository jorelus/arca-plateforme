import { useState } from 'react'
import { api } from '../api/client.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { ActionsLigne, ConfirmationRetrait, FormulaireRubrique } from './DialogueDossier.tsx'
import type { DroitsDossier } from './familleCarriere.ts'
import { montantGourdes } from './formats.ts'
import type { Referentiels } from './types.ts'

type TypePret = 'BANQUE' | 'INTERNE'

interface PretVue {
  id: number
  type: TypePret
  banqueCode: string | null
  banque: string | null
  montant: number
  datePret: string | null
  mensualite: number | null
  dateFin: string | null
  /** Solde donné par le prêteur, à la date soldeAu. */
  soldeReleve: number | null
  soldeAu: string | null
  /** Calculés à ce jour par le serveur ; null s'il manque une donnée. */
  soldeRestant: number | null
  finPrevue: string | null
  rembourseLe: string | null
  version: number
}

const titrePret = (p: PretVue) => (p.type === 'BANQUE' ? `Prêt à la banque : ${p.banque}` : 'Prêt interne (ARCA)')

/** Prêts de l'agent, à une banque ou internes ; même confidentialité que la rémunération. */
export default function RubriquePrets({
  agentId,
  droits,
  onDemande,
}: {
  agentId: number
  droits?: DroitsDossier
  onDemande: () => void
}) {
  const url = `/api/rh/agents/${agentId}/prets`
  const { donnees, erreur, recharger } = useDonnees<{ masquee: boolean; prets: PretVue[] }>(url)
  const [ouvert, setOuvert] = useState<PretVue | 'nouveau' | null>(null)
  const [aRetirer, setARetirer] = useState<PretVue | null>(null)

  return (
    <section aria-label="Prêts" className="teinte-violet">
      <div className="barre-onglet">
        <h3>Prêts</h3>
        {droits?.gerer && donnees && !donnees.masquee && (
          <button className="secondaire" onClick={() => setOuvert('nouveau')}>
            Ajouter un prêt
          </button>
        )}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.masquee && <p className="alerte alerte-info">Les prêts ne sont visibles que par l'agent et la RH.</p>}
      {donnees && !donnees.masquee && donnees.prets.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun prêt enregistré</strong>
          <span className="discret">Prêt à une banque ou prêt interne accordé par l'ARCA.</span>
        </div>
      )}
      {donnees && donnees.prets.length > 0 && (
        <ol className="frise">
          {donnees.prets.map((p) => (
            <li key={p.id} className={p.rembourseLe ? '' : 'frise-en-cours'}>
              <div className="frise-dates">{p.datePret ? dateFr(p.datePret) : 'Date non précisée'}</div>
              <div className="frise-corps">
                <strong>{titrePret(p)}</strong>
                <span>
                  {montantGourdes(p.montant)}
                  {p.mensualite !== null && `, ${montantGourdes(p.mensualite)} par mois`}
                </span>
                {p.rembourseLe ? (
                  <span className="discret">Remboursé le {dateFr(p.rembourseLe)}</span>
                ) : (
                  <>
                    <span>
                      Solde restant :{' '}
                      {p.soldeRestant === null ? (
                        <span className="non-renseigne">à compléter (mensualité et date du prêt)</span>
                      ) : (
                        <strong>{montantGourdes(p.soldeRestant)}</strong>
                      )}
                    </span>
                    {p.finPrevue && <span className="discret">Fin prévue le {dateFr(p.finPrevue)}</span>}
                    {p.soldeRestant !== null && (
                      <span className="discret petit">
                        {p.soldeRestant === 0
                          ? 'Le prêt semble soldé : indiquez la date de remboursement.'
                          : p.soldeAu
                            ? `Calculé depuis le relevé du ${dateFr(p.soldeAu)}`
                            : 'Calculé sans les intérêts : un relevé du prêteur le précise'}
                      </span>
                    )}
                  </>
                )}
              </div>
              <ActionsLigne droits={droits} onModifier={() => setOuvert(p)} onRetirer={() => setARetirer(p)} />
            </li>
          ))}
        </ol>
      )}
      {ouvert && (
        <FormulairePret
          url={url}
          pret={ouvert === 'nouveau' ? undefined : ouvert}
          demande={ouvert !== 'nouveau' && !droits?.modifier}
          onFermer={() => setOuvert(null)}
          onFait={(demandee) => {
            setOuvert(null)
            if (demandee) onDemande()
            else recharger()
          }}
        />
      )}
      {aRetirer && (
        <ConfirmationRetrait
          titre="Retirer ce prêt ?"
          objet={`${titrePret(aRetirer)}, ${montantGourdes(aRetirer.montant)}`}
          onFermer={() => setARetirer(null)}
          retirer={async () => {
            await api.supprimer(`${url}/${aRetirer.id}`)
            setARetirer(null)
            recharger()
          }}
        >
          À retirer seulement s'il a été saisi par erreur. Pour un prêt soldé, indiquez plutôt la date de remboursement.
        </ConfirmationRetrait>
      )}
    </section>
  )
}

function FormulairePret({
  url,
  pret,
  demande,
  onFermer,
  onFait,
}: {
  url: string
  pret?: PretVue
  demande: boolean
  onFermer: () => void
  onFait: (demandee: boolean) => void
}) {
  const { donnees: referentiels } = useDonnees<Referentiels>('/api/rh/referentiels')
  const [type, setType] = useState<TypePret>(pret?.type ?? 'BANQUE')
  const [banqueCode, setBanqueCode] = useState(pret?.banqueCode ?? '')
  const [montant, setMontant] = useState(pret ? String(pret.montant) : '')
  const [datePret, setDatePret] = useState(pret?.datePret ?? '')
  const [mensualite, setMensualite] = useState(String(pret?.mensualite ?? ''))
  const [dateFin, setDateFin] = useState(pret?.dateFin ?? '')
  const [soldeReleve, setSoldeReleve] = useState(String(pret?.soldeReleve ?? ''))
  const [soldeAu, setSoldeAu] = useState(pret?.soldeAu ?? '')
  const [rembourseLe, setRembourseLe] = useState(pret?.rembourseLe ?? '')
  const banques = [...(referentiels?.banques ?? [])]
  // La banque actuelle reste choisie, le temps du chargement ou si elle a quitté la liste.
  if (pret?.banqueCode && !banques.some((b) => b.code === pret.banqueCode))
    banques.unshift({ code: pret.banqueCode, libelle: pret.banque ?? pret.banqueCode })

  const envoyer = async (motif: string | null) => {
    const saisie = {
      type,
      banqueCode: type === 'BANQUE' ? banqueCode : null,
      montant: Number(montant),
      datePret: datePret || null,
      mensualite: mensualite === '' ? null : Number(mensualite),
      dateFin: dateFin || null,
      soldeReleve: soldeReleve === '' ? null : Number(soldeReleve),
      soldeAu: soldeAu || null,
      rembourseLe: rembourseLe || null,
    }
    if (pret && demande) await api.post(`${url}/${pret.id}/demandes-modification`, { saisie, motif })
    else if (pret) await api.put(`${url}/${pret.id}?version=${pret.version}`, saisie)
    else await api.post(url, saisie)
    onFait(demande)
  }

  return (
    <FormulaireRubrique
      titre={pret ? (demande ? 'Demander une modification du prêt' : 'Modifier le prêt') : 'Ajouter un prêt'}
      libelle={pret ? 'Enregistrer' : 'Ajouter'}
      demande={demande}
      onFermer={onFermer}
      envoyer={envoyer}
    >
      <Intro icone="banque" teinte="violet">
        Visible seulement par l'agent et la RH, comme le salaire.
      </Intro>
      <label>
        Type de prêt
        <select value={type} onChange={(e) => setType(e.target.value as TypePret)}>
          <option value="BANQUE">Prêt à la banque</option>
          <option value="INTERNE">Prêt interne (accordé par l'ARCA)</option>
        </select>
      </label>
      {type === 'BANQUE' && (
        <label>
          <span>
            Banque <Requis />
          </span>
          <select required value={banqueCode} onChange={(e) => setBanqueCode(e.target.value)}>
            <option value="">Choisir la banque</option>
            {banques.map((b) => (
              <option key={b.code} value={b.code}>
                {b.libelle}
              </option>
            ))}
          </select>
        </label>
      )}
      <label>
        <span>
          Montant (HTG) <Requis />
        </span>
        <input
          type="number"
          required
          min="0.01"
          step="0.01"
          value={montant}
          onChange={(e) => setMontant(e.target.value)}
        />
      </label>
      <label>
        Date du prêt
        <input type="date" max={aujourdhuiIso()} value={datePret} onChange={(e) => setDatePret(e.target.value)} />
      </label>
      <label>
        Mensualité (HTG)
        <input
          type="number"
          min="0.01"
          max={montant || undefined}
          step="0.01"
          value={mensualite}
          onChange={(e) => setMensualite(e.target.value)}
        />
        <span className="discret petit">Avec la date du prêt, elle sert à calculer le solde restant.</span>
      </label>
      <label>
        Fin prévue
        <input type="date" min={datePret || undefined} value={dateFin} onChange={(e) => setDateFin(e.target.value)} />
        <span className="discret petit">Vide : calculée d'après la mensualité.</span>
      </label>
      <label>
        Solde relevé (HTG)
        <input
          type="number"
          min="0"
          step="0.01"
          required={soldeAu !== ''}
          value={soldeReleve}
          onChange={(e) => setSoldeReleve(e.target.value)}
        />
        <span className="discret petit">Facultatif : le solde donné par la banque ou la comptabilité.</span>
      </label>
      <label>
        Date du relevé
        <input
          type="date"
          required={soldeReleve !== ''}
          min={datePret || undefined}
          max={aujourdhuiIso()}
          value={soldeAu}
          onChange={(e) => setSoldeAu(e.target.value)}
        />
      </label>
      <label>
        Remboursé le
        <input
          type="date"
          min={datePret || undefined}
          max={aujourdhuiIso()}
          value={rembourseLe}
          onChange={(e) => setRembourseLe(e.target.value)}
        />
        <span className="discret petit">Laissez vide tant que le prêt est en cours.</span>
      </label>
    </FormulaireRubrique>
  )
}
