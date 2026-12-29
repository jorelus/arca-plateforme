import { useState } from 'react'
import { api } from '../api/client.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, useDonnees } from '../composants/outils.ts'
import { DialogueDecisionPapier } from './DecisionPapier.tsx'
import { ConfirmationRetrait, FormulaireRubrique } from './DialogueDossier.tsx'
import { AjoutAgent, ChampsOrganisation } from './FormulaireFormation.tsx'
import { montantGourdes } from './formats.ts'
import {
  corpsOrganisation,
  organisationDe,
  totauxPlan,
  type AgentFormation,
  type FormationPrevue,
  type PlanFormation,
} from './planFormation.ts'

export type EtapePlan = 'soumettre' | 'approuver' | 'renvoyer' | 'reviser' | 'omrh' | 'papier'
export type EtapeFormation = 'ecarter' | 'annuler' | 'organiser' | 'realiser' | 'supprimer'

function Motif({ valeur, onChange }: { valeur: string; onChange: (v: string) => void }) {
  return (
    <label>
      <span>
        Motif <Requis />
      </span>
      <textarea required maxLength={500} rows={3} value={valeur} onChange={(e) => onChange(e.target.value)} />
    </label>
  )
}

/** Étape du plan entier : soumission, décision de la Direction générale, envoi à l'OMRH. */
export function DialoguePlan({
  plan,
  quoi,
  onFermer,
  onFait,
}: {
  plan: PlanFormation
  quoi: EtapePlan
  onFermer: () => void
  onFait: (message: string) => void
}) {
  const [texte, setTexte] = useState(quoi === 'omrh' ? (plan.omrhReference ?? '') : '')
  const [le, setLe] = useState(plan.omrhLe ?? aujourdhuiIso())
  const url = `/api/rh/plans-formation/${plan.exercice}`
  const attente = plan.formations.filter((f) => f.etat === 'RETENUE')
  const aEtudier = plan.formations.filter((f) => f.etat === 'PROPOSEE').length
  const { cout, agents } = totauxPlan(attente)
  const resume = `${attente.length} formation${attente.length > 1 ? 's' : ''}, ${agents} agent${agents > 1 ? 's' : ''}, ${montantGourdes(cout)}`
  if (quoi === 'papier') {
    return plan.actions.papier ? (
      <DialogueDecisionPapier
        interimaire={plan.actions.papier}
        url={url}
        objet={`Plan de formation ${plan.libelle} : ${resume}`}
        libelles={{ accorder: 'Plan approuvé', refuser: 'Plan renvoyé à la RH' }}
        version={plan.version}
        onFermer={onFermer}
        onFait={() => onFait('Décision enregistrée.')}
      />
    ) : null
  }
  const etapes = {
    soumettre: {
      titre: 'Soumettre le plan ?',
      libelle: 'Soumettre à la Direction générale',
      intro: `${resume}. Le plan ne se modifie plus jusqu'à la décision.${
        aEtudier ? ` Attention : ${aEtudier} proposition${aEtudier > 1 ? 's' : ''} encore à étudier, non comprise${aEtudier > 1 ? 's' : ''}.` : ''
      }`,
      envoyer: async () => {
        await api.post(`${url}/soumission`, {})
        onFait('Plan soumis : la Direction générale est prévenue.')
      },
    },
    approuver: {
      titre: 'Approuver le plan ?',
      libelle: 'Approuver',
      intro: `${resume}. La RH, les directions et les agents désignés seront prévenus.`,
      envoyer: async () => {
        await api.post(`${url}/decision`, { approuver: true, motif: null, version: plan.version })
        onFait('Plan approuvé.')
      },
    },
    renvoyer: {
      titre: 'Renvoyer le plan à la RH ?',
      libelle: 'Renvoyer',
      intro: 'La RH corrige le plan, puis le soumet de nouveau.',
      envoyer: async () => {
        await api.post(`${url}/decision`, { approuver: false, motif: texte.trim(), version: plan.version })
        onFait('Plan renvoyé à la RH.')
      },
    },
    reviser: {
      titre: "Revenir sur l'approbation du DGA ?",
      libelle: 'Renvoyer le plan à la RH',
      intro: 'Les formations approuvées par le DGA attendront une nouvelle décision. La RH, le DGA et les agents désignés seront prévenus.',
      envoyer: async () => {
        await api.post(`${url}/revision`, { motif: texte.trim() })
        onFait('Plan renvoyé à la RH.')
      },
    },
    omrh: {
      titre: "Envoi du plan à l'OMRH",
      libelle: 'Enregistrer',
      intro: "Le plan de formation s'établit en collaboration avec l'OMRH (décret du 17 mai 2005, art. 45).",
      envoyer: async () => {
        await api.post(`${url}/omrh`, { le, reference: texte.trim() || null })
        onFait("Envoi à l'OMRH enregistré.")
      },
    },
  }[quoi]
  const avecMotif = quoi === 'renvoyer' || quoi === 'reviser'
  return (
    <FormulaireRubrique titre={etapes.titre} libelle={etapes.libelle} demande={false} onFermer={onFermer} envoyer={etapes.envoyer}>
      <Intro icone="diplome" teinte={avecMotif ? 'brique' : 'bleu'} titre={`Plan de formation ${plan.libelle}`}>
        {etapes.intro}
      </Intro>
      {avecMotif && <Motif valeur={texte} onChange={setTexte} />}
      {quoi === 'omrh' && (
        <>
          <label>
            <span>
              Date d'envoi <Requis />
            </span>
            <input type="date" required max={aujourdhuiIso()} value={le} onChange={(e) => setLe(e.target.value)} />
          </label>
          <label>
            Référence de la lettre
            <input maxLength={150} value={texte} onChange={(e) => setTexte(e.target.value)} />
          </label>
        </>
      )}
    </FormulaireRubrique>
  )
}

/** Étape d'une formation : écart, annulation, organisation, réalisation, retrait. */
export function DialogueFormation({
  plan,
  formation: f,
  quoi,
  onFermer,
  onFait,
}: {
  plan: PlanFormation
  formation: FormationPrevue
  quoi: EtapeFormation
  onFermer: () => void
  onFait: (message: string) => void
}) {
  const [motif, setMotif] = useState('')
  const [organisation, setOrganisation] = useState(() => organisationDe(f))
  const url = `/api/rh/formations-prevues/${f.id}`
  const objet = `${f.intitule}, ${f.direction}`

  if (quoi === 'realiser') return <Realisation plan={plan} formation={f} onFermer={onFermer} onFait={onFait} />
  if (quoi === 'supprimer') {
    return (
      <ConfirmationRetrait
        titre="Retirer cette formation ?"
        objet={objet}
        onFermer={onFermer}
        retirer={async () => {
          await api.supprimer(url)
          onFait('Formation retirée.')
        }}
      >
        Elle disparaît du plan.
      </ConfirmationRetrait>
    )
  }
  const etapes = {
    ecarter: {
      titre: 'Écarter la formation ?',
      libelle: 'Écarter',
      intro: "La personne qui l'a proposée recevra ce motif. Vous pourrez encore la retenir plus tard.",
      envoyer: async () => {
        await api.post(`${url}/ecart`, { motif: motif.trim() })
        onFait('Formation écartée.')
      },
    },
    annuler: {
      titre: 'Annuler la formation approuvée ?',
      libelle: 'Annuler la formation',
      intro: 'La RH, la direction et les agents désignés recevront ce motif.',
      envoyer: async () => {
        await api.post(`${url}/annulation`, { motif: motif.trim() })
        onFait('Formation annulée.')
      },
    },
    organiser: {
      titre: 'Organiser la formation',
      libelle: 'Enregistrer',
      intro: 'Les agents désignés sont prévenus des dates.',
      envoyer: async () => {
        await api.put(`${url}/organisation`, { ...corpsOrganisation(organisation), version: f.version })
        onFait('Organisation enregistrée.')
      },
    },
  }[quoi]
  return (
    <FormulaireRubrique titre={etapes.titre} libelle={etapes.libelle} demande={false} onFermer={onFermer} envoyer={etapes.envoyer}>
      <Intro icone="diplome" teinte={quoi === 'organiser' ? 'bleu' : 'brique'} titre={objet}>
        {etapes.intro}
      </Intro>
      {quoi === 'organiser' ? (
        <ChampsOrganisation plan={plan} valeur={organisation} onChange={setOrganisation} />
      ) : (
        <Motif valeur={motif} onChange={setMotif} />
      )}
    </FormulaireRubrique>
  )
}

/** Formation faite : dates réelles et présents ; elle s'inscrit au dossier de chacun d'eux. */
function Realisation({
  plan,
  formation: f,
  onFermer,
  onFait,
}: {
  plan: PlanFormation
  formation: FormationPrevue
  onFermer: () => void
  onFait: (message: string) => void
}) {
  const { donnees: agents } = useDonnees<AgentFormation[]>('/api/rh/formations-prevues/agents')
  const [organisation, setOrganisation] = useState(() => organisationDe(f))
  const [lignes, setLignes] = useState(() => f.participants.map((a) => ({ agent: a, present: true, certificat: false })))
  const presents = lignes.filter((l) => l.present)
  const changer = (id: number, modifs: { present?: boolean; certificat?: boolean }) =>
    setLignes(lignes.map((l) => (l.agent.id === id ? { ...l, ...modifs } : l)))
  return (
    <FormulaireRubrique
      titre="Enregistrer la formation réalisée"
      libelle="Inscrire aux dossiers"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/rh/formations-prevues/${f.id}/realisation`, {
          ...corpsOrganisation(organisation),
          presents: presents.map((l) => ({ agentId: l.agent.id, certificat: l.certificat })),
        })
        onFait(`Formation inscrite au dossier de ${presents.length} agent${presents.length > 1 ? 's' : ''}.`)
      }}
    >
      <Intro icone="diplome" teinte="vert" titre={`${f.intitule}, ${f.direction}`}>
        Cochez les présents. Un certificat reçu plus tard s'ajoute dans le dossier de l'agent.
      </Intro>
      <ChampsOrganisation
        plan={plan}
        valeur={organisation}
        onChange={setOrganisation}
        datesRequises
        finMax={aujourdhuiIso()}
      />
      <fieldset className="pleine-largeur">
        <legend>Agents présents</legend>
        {lignes.length > 0 && (
          <ul className="agents-designes">
            {lignes.map((l) => (
              <li key={l.agent.id}>
                <label className="case">
                  <input
                    type="checkbox"
                    checked={l.present}
                    onChange={(e) => changer(l.agent.id, { present: e.target.checked, certificat: false })}
                  />
                  {l.agent.nom}
                </label>
                <label className="case">
                  <input
                    type="checkbox"
                    aria-label={`Certificat obtenu par ${l.agent.nom}`}
                    disabled={!l.present}
                    checked={l.certificat}
                    onChange={(e) => changer(l.agent.id, { certificat: e.target.checked })}
                  />
                  Certificat obtenu
                </label>
              </li>
            ))}
          </ul>
        )}
        <AjoutAgent
          agents={agents}
          exclus={lignes.map((l) => l.agent.id)}
          onAjout={(agent) => setLignes([...lignes, { agent, present: true, certificat: false }])}
        />
      </fieldset>
    </FormulaireRubrique>
  )
}
