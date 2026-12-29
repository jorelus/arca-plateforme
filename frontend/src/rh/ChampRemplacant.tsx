import { useState } from 'react'
import { api } from '../api/client.ts'
import ChoixListe from '../composants/ChoixListe.tsx'
import { Intro, Section } from '../composants/Formulaire.tsx'
import { dateFr, useDonnees } from '../composants/outils.ts'
import { FormulaireRubrique } from './DialogueDossier.tsx'
import type { RemplacantsPossibles } from './interims.ts'
import type { DemandeDetail } from './types.ts'

/** Remplaçant qu'un responsable propose dans sa demande de congé. Rien ne s'affiche pour les autres agents. */
export function SectionRemplacant({ du, au, valeur, onChange }: PropsChoix) {
  const { donnees } = useDonnees<RemplacantsPossibles>(adresse(du, au))
  if (!donnees?.responsable) return null
  return (
    <Section titre="Votre remplaçant" icone="utilisateurs" teinte="bleu" colonnes={false}>
      {donnees.dg && (
        <p className="alerte alerte-info" role="note">
          Votre congé est enregistré dès l'envoi, sans accord à demander.
        </p>
      )}
      <Choix key={`${du} ${au}`} possibles={donnees} requis={false} valeur={valeur} onChange={onChange} />
    </Section>
  )
}

/** Le responsable propose son remplaçant, ou en change, une fois la demande déposée. */
export function ProposerRemplacant({
  demande,
  onFermer,
  onFait,
}: {
  demande: DemandeDetail
  onFermer: () => void
  onFait: (d: DemandeDetail) => void
}) {
  const { id, dateDebut, dateFin } = demande.demande
  const [choisi, setChoisi] = useState(demande.interim?.remplacantId ?? null)
  const { donnees, erreur } = useDonnees<RemplacantsPossibles>(adresse(dateDebut, dateFin))
  return (
    <FormulaireRubrique
      titre="Proposer mon remplaçant"
      libelle="Proposer"
      demande={false}
      onFermer={onFermer}
      envoyer={async () =>
        onFait(await api.put<DemandeDetail>(`/api/rh/conges/${id}/remplacant`, { remplacantId: choisi }))
      }
    >
      <Intro icone="utilisateurs" teinte="bleu" titre={`Congé du ${dateFr(dateDebut)} au ${dateFr(dateFin)}`}>
        Cette personne aura vos accès pendant votre absence.
      </Intro>
      {donnees ? (
        <Choix possibles={donnees} requis valeur={choisi} onChange={setChoisi} />
      ) : (
        <p className={erreur ? 'alerte alerte-erreur' : 'discret'}>{erreur ?? 'Chargement…'}</p>
      )}
    </FormulaireRubrique>
  )
}

interface PropsChoix {
  du: string
  au: string
  valeur: number | null
  onChange: (id: number | null) => void
}

function adresse(du: string, au: string): string | null {
  return du && au && au >= du ? `/api/rh/conges/remplacants?du=${du}&au=${au}` : null
}

function Choix({
  possibles: { candidats, dg },
  requis,
  valeur,
  onChange,
}: Pick<PropsChoix, 'valeur' | 'onChange'> & { possibles: RemplacantsPossibles; requis: boolean }) {
  const choisi = candidats.find((c) => c.utilisateurId === valeur)
  return (
    <>
      <ChoixListe
        libelle="Remplaçant proposé"
        requis={requis}
        valeur={valeur}
        onChange={onChange}
        saisieInitiale={choisi?.nom ?? ''}
        vide="Aucun responsable de même rang."
        options={candidats.map((c) => ({
          id: c.utilisateurId,
          libelle: c.nom,
          detail: c.detail,
          empechement: c.empechement ?? undefined,
        }))}
      />
      {choisi?.empechement && (
        <p className="alerte alerte-attention" role="note">
          {choisi.nom} est {choisi.empechement} : choisissez une autre personne.
        </p>
      )}
      <p className="aide">
        {dg
          ? "Votre choix vaut désignation. Pour une personne extérieure à l'ARCA, laissez vide et indiquez-la ensuite sur la page Intérims."
          : "Un responsable de même rang que vous, avec les mêmes pouvoirs jusqu'à votre retour (décret du 17 mai 2005 sur l'organisation de l'administration centrale, art. 172). Le DG voit ce nom avec votre demande et désigne en accordant le congé."}
      </p>
    </>
  )
}
