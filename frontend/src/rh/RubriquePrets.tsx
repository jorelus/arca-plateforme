import { useState } from 'react'
import { api } from '../api/client.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { ActionsLigne, ConfirmationRetrait, FormulaireRubrique } from './DialogueDossier.tsx'
import type { DroitsDossier } from './familleCarriere.ts'
import { montantGourdes } from './formats.ts'
import type { Referentiels } from './types.ts'
import { DecisionSurPapier } from './DecisionPapier.tsx'
import type { PapierSigne, TitreDecisionPret } from './decisionPapier.ts'

type TypePret = 'BANQUE' | 'INTERNE'

interface PretVue {
  id: number
  type: TypePret
  /** Prêt interne demandé par l'agent : DEMANDE attend la DRH, VISE attend la Direction générale. */
  etat: 'DEMANDE' | 'VISE' | 'ACCORDE' | 'REFUSE'
  motifRefus: string | null
  /** Décision finale d'un prêt interne : à quel titre, par qui, et motif si le DG est revenu dessus. */
  decideA?: TitreDecisionPret | null
  papier?: PapierSigne | null
  decidePar?: string | null
  motifRevision?: string | null
  banqueCode: string | null
  banque: string | null
  montant: number
  datePret: string | null
  mensualite: number | null
  dateFin: string | null
  /** Solde donné par le prêteur, à la date soldeAu. */
  soldeReleve: number | null
  soldeAu: string | null
  /** Prêt interne : calculés à ce jour par le serveur. Banque : dernier relevé et fin du contrat. */
  soldeRestant: number | null
  finPrevue: string | null
  rembourseLe: string | null
  version: number
}

interface PretsVue {
  masquee: boolean
  /** L'agent connecté est dans son propre dossier. */
  peutDemander: boolean
  /** Dossier du DG : ses prêts internes reviennent au ministre. */
  ministreDecide?: boolean
  /** Salaire mensuel hors primes et retenue du mois ; null si masqué. */
  retenue: { salaire: number | null; retenue: number; net: number | null } | null
  prets: PretVue[]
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
  const { donnees, erreur, recharger } = useDonnees<PretsVue>(url)
  const [ouvert, setOuvert] = useState<PretVue | 'nouveau' | null>(null)
  const [aRetirer, setARetirer] = useState<PretVue | null>(null)
  const [saisieAgent, setSaisieAgent] = useState(false)
  const [aAnnuler, setAAnnuler] = useState<PretVue | null>(null)

  return (
    <section aria-label="Prêts" className="teinte-violet">
      <div className="barre-onglet">
        <h3>Prêts</h3>
        {droits?.gerer && donnees && !donnees.masquee && (
          <button className="secondaire" onClick={() => setOuvert('nouveau')}>
            Ajouter un prêt
          </button>
        )}
        {donnees?.peutDemander && !droits?.gerer && (
          <button className="secondaire" onClick={() => setSaisieAgent(true)}>
            Demander ou déclarer un prêt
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
      {donnees?.retenue && donnees.retenue.retenue > 0 && (
        <p className="alerte alerte-info">
          Retenue pour les prêts internes : <strong>{montantGourdes(donnees.retenue.retenue)}</strong> par mois.{' '}
          {donnees.retenue.net === null || donnees.retenue.salaire === null ? (
            "Le salaire n'est pas renseigné au dossier."
          ) : (
            <>
              Salaire mensuel après retenue : <strong>{montantGourdes(donnees.retenue.net)}</strong> au lieu de{' '}
              {montantGourdes(donnees.retenue.salaire)}, hors primes.
            </>
          )}
        </p>
      )}
      {donnees && donnees.prets.length > 0 && (
        <ol className="frise">
          {donnees.prets.map((p) => (
            <li key={p.id} className={p.rembourseLe || p.etat !== 'ACCORDE' ? '' : 'frise-en-cours'}>
              <div className="frise-dates">
                {p.etat === 'DEMANDE' || p.etat === 'VISE' ? 'Demandé' : p.etat === 'REFUSE' ? 'Refusé' : p.datePret ? dateFr(p.datePret) : 'Date non précisée'}
              </div>
              <div className="frise-corps">
                <strong>{titrePret(p)}</strong>
                <span>
                  {montantGourdes(p.montant)}
                  {p.mensualite !== null &&
                    `, ${montantGourdes(p.mensualite)} par mois${p.type === 'BANQUE' ? ' (capital et intérêts)' : ''}`}
                </span>
                {p.etat === 'DEMANDE' ? (
                  <span className="pastille pastille-attente">Attend l'accord de la DRH, puis de la Direction générale</span>
                ) : p.etat === 'VISE' ? (
                  <span className="pastille pastille-attente">
                    {donnees.ministreDecide ? 'Attend la décision du ministre' : "Attend l'accord de la Direction générale"}
                  </span>
                ) : p.etat === 'REFUSE' ? (
                  <span className="discret">Motif du refus : {p.motifRefus}</span>
                ) : p.rembourseLe ? (
                  <span className="discret">Remboursé le {dateFr(p.rembourseLe)}</span>
                ) : (
                  <>
                    <span>
                      {p.type === 'BANQUE' && p.soldeAu ? `Solde au ${dateFr(p.soldeAu)}` : 'Solde restant'} :{' '}
                      {p.soldeRestant === null ? (
                        <span className="non-renseigne">
                          {p.type === 'BANQUE' ? 'à demander à la banque' : 'à compléter (mensualité et date du prêt)'}
                        </span>
                      ) : (
                        <strong>{montantGourdes(p.soldeRestant)}</strong>
                      )}
                    </span>
                    {p.finPrevue && <span className="discret">Fin prévue le {dateFr(p.finPrevue)}</span>}
                    {p.type === 'INTERNE' && (
                      <span className="discret petit">
                        {p.soldeRestant === 0 ? 'Remboursement terminé.' : 'Sans intérêt, retenu sur le salaire.'}
                      </span>
                    )}
                  </>
                )}
                {p.papier && (
                  <span className="discret petit">
                    <DecisionSurPapier papier={p.papier} url={`/api/rh/demandes-pret/${p.id}`} />
                  </span>
                )}
                {p.decideA && !p.papier && (
                  <span className="discret petit">
                    {p.etat === 'ACCORDE' ? 'Accordé' : 'Refusé'} par {p.decidePar} ({p.decideA})
                    {p.motifRevision && p.etat === 'ACCORDE' && `, après révision : ${p.motifRevision}`}
                  </span>
                )}
              </div>
              {p.etat === 'DEMANDE' && donnees.peutDemander && (
                <div className="frise-actions">
                  <button className="lien" onClick={() => setAAnnuler(p)}>
                    Retirer ma demande
                  </button>
                </div>
              )}
              {(p.etat === 'ACCORDE' || (p.etat === 'REFUSE' && droits?.supprimer && !p.decideA)) && (
                <ActionsLigne
                  droits={
                    !droits
                      ? droits
                      : {
                          ...droits,
                          // Une décision de la Direction générale ne se retire pas (Orelus, 23 déc. 2026).
                          supprimer: droits.supprimer && !p.decideA,
                          ...(p.etat === 'ACCORDE' ? {} : { modifier: false, proposer: false }),
                        }
                  }
                  onModifier={() => setOuvert(p)} onRetirer={() => setARetirer(p)} />
              )}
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
      {saisieAgent && (
        <FormulaireAgentPret
          url={url}
          salaire={donnees?.retenue?.net ?? null}
          ministreDecide={donnees?.ministreDecide ?? false}
          onFermer={() => setSaisieAgent(false)}
          onFait={() => {
            setSaisieAgent(false)
            recharger()
          }}
        />
      )}
      {aAnnuler && (
        <ConfirmationRetrait
          titre="Retirer votre demande ?"
          objet={`${titrePret(aAnnuler)}, ${montantGourdes(aAnnuler.montant)}`}
          onFermer={() => setAAnnuler(null)}
          retirer={async () => {
            await api.supprimer(`${url}/demandes/${aAnnuler.id}`)
            setAAnnuler(null)
            recharger()
          }}
        >
          Vous pourrez en faire une autre.
        </ConfirmationRetrait>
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

/** Saisie de l'agent : un prêt interne est une demande, un prêt à la banque une simple déclaration. */
function FormulaireAgentPret({
  url,
  salaire,
  ministreDecide,
  onFermer,
  onFait,
}: {
  url: string
  /** Salaire après les retenues déjà en cours. */
  salaire: number | null
  ministreDecide: boolean
  onFermer: () => void
  onFait: () => void
}) {
  const { donnees: referentiels } = useDonnees<Referentiels>('/api/rh/referentiels')
  const [type, setType] = useState<TypePret>('INTERNE')
  const [banqueCode, setBanqueCode] = useState('')
  const [montant, setMontant] = useState('')
  const [mensualite, setMensualite] = useState('')
  const [datePret, setDatePret] = useState('')
  const [dateFin, setDateFin] = useState('')
  const interne = type === 'INTERNE'
  const m = Number(mensualite)
  const mois = interne && m > 0 && Number(montant) >= m ? Math.ceil(Number(montant) / m) : null

  return (
    <FormulaireRubrique
      titre={interne ? 'Demander un prêt interne' : 'Déclarer un prêt à la banque'}
      libelle={interne ? 'Envoyer la demande' : 'Enregistrer'}
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`${url}/demandes`, {
          type,
          banqueCode: interne ? null : banqueCode,
          montant: Number(montant),
          mensualite: m,
          datePret: interne ? null : datePret || null,
          dateFin: interne ? null : dateFin || null,
        })
        onFait()
      }}
    >
      <Intro icone="banque" teinte="violet">
        {interne
          ? `Prêt de l'ARCA, sans intérêt. ${ministreDecide ? 'Le ministre décide sur papier, et la DRH enregistre sa décision.' : 'La DRH, puis la Direction générale, répondent à la demande.'} Une fois le prêt accordé, la mensualité est retenue sur votre salaire.`
          : 'Vous payez vous-même votre banque, qui fixe les intérêts : rien n\'est retenu sur votre salaire. SIGA garde seulement ce que vous déclarez.'}
      </Intro>
      <label>
        Type de prêt
        <select value={type} onChange={(e) => setType(e.target.value as TypePret)}>
          <option value="INTERNE">Prêt interne (accordé par l'ARCA)</option>
          <option value="BANQUE">Prêt externe, à la banque</option>
        </select>
      </label>
      {!interne && (
        <label>
          <span>
            Banque <Requis />
          </span>
          <select required value={banqueCode} onChange={(e) => setBanqueCode(e.target.value)}>
            <option value="">Choisir la banque</option>
            {referentiels?.banques.map((b) => (
              <option key={b.code} value={b.code}>
                {b.libelle}
              </option>
            ))}
          </select>
        </label>
      )}
      <label>
        <span>
          {interne ? 'Montant demandé (HTG)' : 'Montant emprunté (HTG)'} <Requis />
        </span>
        <input type="number" required min="0.01" step="0.01" value={montant} onChange={(e) => setMontant(e.target.value)} />
      </label>
      <label>
        <span>
          Remboursé chaque mois (HTG) <Requis />
        </span>
        <input
          type="number"
          required
          min="0.01"
          max={(interne && montant) || undefined}
          step="0.01"
          value={mensualite}
          onChange={(e) => setMensualite(e.target.value)}
        />
        <span className="discret petit">
          {interne ? 'Montant retenu sur votre salaire.' : 'Ce que vous versez à la banque, capital et intérêts compris.'}
        </span>
      </label>
      {mois !== null && (
        <p className="alerte alerte-info">
          Remboursé en {mois} mois.
          {salaire !== null && salaire >= m && ` Salaire mensuel après retenue : ${montantGourdes(salaire - m)}, hors primes.`}
        </p>
      )}
      {!interne && (
        <>
          <label>
            Date du prêt
            <input type="date" max={aujourdhuiIso()} value={datePret} onChange={(e) => setDatePret(e.target.value)} />
          </label>
          <label>
            Fin prévue
            <input type="date" min={datePret || undefined} value={dateFin} onChange={(e) => setDateFin(e.target.value)} />
          </label>
        </>
      )}
    </FormulaireRubrique>
  )
}

/** Ajout ou modification d'un prêt ; la banque n'est demandée que pour un prêt bancaire. */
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
        {type === 'INTERNE' && !pret && (
          <span className="discret petit">Pour un prêt déjà accordé ; une nouvelle demande vient de l'agent.</span>
        )}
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
          max={(type === 'INTERNE' && montant) || undefined}
          step="0.01"
          value={mensualite}
          onChange={(e) => setMensualite(e.target.value)}
        />
        <span className="discret petit">
          {type === 'INTERNE'
            ? 'Retenue sur le salaire, sans intérêt. Avec la date du prêt, elle donne le solde restant.'
            : "Versée par l'agent à la banque, capital et intérêts compris."}
        </span>
      </label>
      <label>
        Fin prévue
        <input type="date" min={datePret || undefined} value={dateFin} onChange={(e) => setDateFin(e.target.value)} />
        {type === 'INTERNE' && <span className="discret petit">Vide : calculée d'après la mensualité.</span>}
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
