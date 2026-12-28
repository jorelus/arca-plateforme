import { useState } from 'react'
import { api } from '../api/client.ts'
import { CarteFiche, Ligne } from '../composants/Fiche.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { FormulaireRubrique } from './DialogueDossier.tsx'
import { FormulaireProche } from './RubriqueFamille.tsx'
import type { FicheProtection, ProtectionVue } from './disciplineProtection.ts'
import { LIBELLES_LIEN, type DroitsDossier, type ProcheVue } from './familleCarriere.ts'

/** Assurance santé et pension de retraite ; les échéances de retraite viennent de la date de naissance. */
export default function RubriqueProtection({
  agentId,
  droits,
  onDemande,
}: {
  agentId: number
  droits?: DroitsDossier
  onDemande: () => void
}) {
  const url = `/api/rh/agents/${agentId}/protection`
  const { donnees: p, erreur, recharger } = useDonnees<ProtectionVue>(url)
  const { donnees: proches, recharger: rechargerProches } = useDonnees<ProcheVue[]>(`/api/rh/agents/${agentId}/proches`)
  const beneficiaires = proches?.filter((x) => x.beneficiairePension) ?? []
  const [ouvert, setOuvert] = useState(false)
  const [beneficiaire, setBeneficiaire] = useState<ProcheVue | 'nouveau' | null>(null)
  const changer = droits?.modifier || droits?.proposer
  const f = p?.fiche
  const prevue = f?.dateRetraitePrevue ?? p?.retraiteNormaleLe
  const libelleBouton = !f
    ? droits?.gerer && "Remplir l'assurance et la retraite"
    : droits?.modifier
      ? 'Modifier'
      : droits?.proposer && 'Demander une modification'

  return (
    <section aria-label="Assurance et retraite" className="teinte-bleu">
      <div className="barre-onglet">
        <h3>Assurance et retraite</h3>
        {p && !p.masquee && libelleBouton && (
          <button className="secondaire" onClick={() => setOuvert(true)}>
            {libelleBouton}
          </button>
        )}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {p?.masquee && (
        <p className="alerte alerte-info">L'assurance et la pension ne sont visibles que par l'agent et la RH.</p>
      )}
      {p && !p.masquee && (
        <div className="grille-cartes">
          <CarteFiche titre="Assurance santé" icone="bouclier" teinte="bleu" sousTitre="Couverture de l'agent">
            <Ligne libelle="Assureur">{f?.assureur}</Ligne>
            <Ligne libelle="N° d'assuré">
              {f?.numeroAssurance && <code className="code-entite">{f.numeroAssurance}</code>}
            </Ligne>
            <Ligne libelle="Depuis le">{f?.assuranceDebut && dateFr(f.assuranceDebut)}</Ligne>
            {f?.assuranceFin && (
              <Ligne libelle="Jusqu'au">
                {dateFr(f.assuranceFin)}
                {f.assuranceFin < aujourdhuiIso() && ' (échue)'}
              </Ligne>
            )}
          </CarteFiche>
          <CarteFiche titre="Retraite" icone="sablier" teinte="violet" sousTitre="Pension civile de retraite">
            <Ligne libelle="N° de pension">
              {f?.numeroPension && <code className="code-entite">{f.numeroPension}</code>}
            </Ligne>
            <Ligne libelle="Retraite prévue">
              {prevue && (
                <>
                  <strong>{dateFr(prevue)}</strong> {f?.dateRetraitePrevue ? '(fixée par la RH)' : '(58 ans)'}
                </>
              )}
            </Ligne>
            {f?.dateRetraitePrevue && p.retraiteNormaleLe && (
              <Ligne libelle="58 ans">{dateFr(p.retraiteNormaleLe)}</Ligne>
            )}
            <Ligne libelle="Départ anticipé">
              {p.retraiteAnticipeeLe && `possible dès le ${dateFr(p.retraiteAnticipeeLe)} (55 ans), rente réduite`}
            </Ligne>
            <Ligne libelle="5 ans de service">
              {dateFr(p.cinqAnsLe)}, en comptant seulement l'ARCA
            </Ligne>
          </CarteFiche>
          <CarteFiche
            titre="Bénéficiaires de la pension"
            icone="utilisateurs"
            teinte="violet"
            sousTitre="En cas de décès de l'agent"
            actions={
              proches &&
              droits?.gerer && (
                <button
                  className="secondaire"
                  aria-label="Ajouter un bénéficiaire"
                  onClick={() => setBeneficiaire('nouveau')}
                >
                  Ajouter
                </button>
              )
            }
          >
            {beneficiaires.map((x) => (
              <Ligne key={x.id} libelle={LIBELLES_LIEN[x.lien]}>
                {x.prenom} {x.nom}{' '}
                {changer && (
                  <button
                    className="lien"
                    aria-label={`${droits?.modifier ? 'Modifier' : 'Demander une modification'} : ${x.prenom} ${x.nom}`}
                    onClick={() => setBeneficiaire(x)}
                  >
                    {droits?.modifier ? 'Modifier' : 'Demander une modification'}
                  </button>
                )}
              </Ligne>
            ))}
            {proches && beneficiaires.length === 0 && (
              <Ligne libelle="Aucun">
                {droits?.gerer ? 'Personne n’est encore désigné' : 'La direction des ressources humaines peut les ajouter'}
              </Ligne>
            )}
          </CarteFiche>
          {f?.observations && (
            <CarteFiche titre="Observations" icone="commentaire" teinte="ambre" className="pleine" libre>
              <p>{f.observations}</p>
            </CarteFiche>
          )}
        </div>
      )}
      {p && !p.masquee && (
        <p className="discret">
          {!p.retraiteNormaleLe && 'La date de naissance manque au dossier : la retraite ne peut pas être calculée. '}
          Décret du 9 octobre 2015 : pension à 58 ans avec au moins cinq ans cotisés (art. 4). Entre 55 et 58 ans, la
          rente baisse de 1 % par année manquante (art. 19).
        </p>
      )}
      {beneficiaire && (
        <FormulaireBeneficiaire
          url={`/api/rh/agents/${agentId}/proches`}
          beneficiaire={beneficiaire === 'nouveau' ? undefined : beneficiaire}
          candidats={changer ? (proches?.filter((x) => !x.beneficiairePension) ?? []) : []}
          demande={!droits?.modifier}
          onFermer={() => setBeneficiaire(null)}
          onFait={(demandee) => {
            setBeneficiaire(null)
            if (demandee) onDemande()
            else rechargerProches()
          }}
        />
      )}
      {ouvert && p && (
        <FormulaireProtection
          url={url}
          fiche={p.fiche}
          calculee={p.retraiteNormaleLe}
          demande={!!p.fiche && !droits?.modifier}
          onFermer={() => setOuvert(false)}
          onFait={(demandee) => {
            setOuvert(false)
            if (demandee) onDemande()
            else recharger()
          }}
        />
      )}
    </section>
  )
}

/** Désigne un proche déjà au dossier, ou enregistre une nouvelle personne : jamais deux saisies du même proche. */
function FormulaireBeneficiaire({
  url,
  beneficiaire,
  candidats,
  demande,
  onFermer,
  onFait,
}: {
  url: string
  beneficiaire?: ProcheVue
  candidats: ProcheVue[]
  demande: boolean
  onFermer: () => void
  onFait: (demandee: boolean) => void
}) {
  const [choisi, setChoisi] = useState(candidats.length > 0 ? String(candidats[0].id) : '')
  const proche = beneficiaire ?? candidats.find((x) => String(x.id) === choisi)
  return (
    <FormulaireProche
      // Une autre personne choisie : le formulaire repart de ses informations.
      key={proche?.id ?? 'nouveau'}
      url={url}
      proche={proche}
      demande={!!proche && demande}
      beneficiaire
      titre={beneficiaire ? 'Modifier le bénéficiaire' : 'Ajouter un bénéficiaire de la pension'}
      choix={
        !beneficiaire &&
        candidats.length > 0 && (
          <label>
            Personne
            <select value={choisi} onChange={(e) => setChoisi(e.target.value)}>
              {candidats.map((x) => (
                <option key={x.id} value={x.id}>
                  {x.prenom} {x.nom} ({LIBELLES_LIEN[x.lien].toLowerCase()})
                </option>
              ))}
              <option value="">Une autre personne…</option>
            </select>
          </label>
        )
      }
      onFermer={onFermer}
      onFait={onFait}
    />
  )
}

/** Assurance et retraite de l'agent ; la date de retraite calculée sert de repère. */
function FormulaireProtection({
  url,
  fiche,
  calculee,
  demande,
  onFermer,
  onFait,
}: {
  url: string
  fiche: FicheProtection | null
  calculee: string | null
  demande: boolean
  onFermer: () => void
  onFait: (demandee: boolean) => void
}) {
  const [assureur, setAssureur] = useState(fiche?.assureur ?? '')
  const [numeroAssurance, setNumeroAssurance] = useState(fiche?.numeroAssurance ?? '')
  const [assuranceDebut, setAssuranceDebut] = useState(fiche?.assuranceDebut ?? '')
  const [assuranceFin, setAssuranceFin] = useState(fiche?.assuranceFin ?? '')
  const [numeroPension, setNumeroPension] = useState(fiche?.numeroPension ?? '')
  const [dateRetraitePrevue, setDateRetraitePrevue] = useState(fiche?.dateRetraitePrevue ?? '')
  const [observations, setObservations] = useState(fiche?.observations ?? '')

  const envoyer = async (motif: string | null) => {
    const saisie = {
      assureur: assureur || null,
      numeroAssurance: numeroAssurance || null,
      assuranceDebut: assuranceDebut || null,
      assuranceFin: assuranceFin || null,
      numeroPension: numeroPension || null,
      dateRetraitePrevue: dateRetraitePrevue || null,
      observations: observations || null,
    }
    if (fiche && demande) await api.post(`${url}/demandes-modification`, { saisie, motif })
    else if (fiche) await api.put(`${url}?version=${fiche.version}`, saisie)
    else await api.post(url, saisie)
    onFait(demande)
  }

  return (
    <FormulaireRubrique
      titre={demande ? "Demander une modification de l'assurance et de la retraite" : 'Assurance et retraite'}
      libelle="Enregistrer"
      demande={demande}
      onFermer={onFermer}
      envoyer={envoyer}
    >
      <Intro icone="bouclier" teinte="bleu">
        Visible seulement par l'agent et la RH. Les personnes à charge se notent dans « Identité et famille ».
      </Intro>
      <label>
        Assureur
        <input
          maxLength={150}
          required={numeroAssurance.trim() !== ''}
          value={assureur}
          placeholder="Ex. : OFATMA"
          onChange={(e) => setAssureur(e.target.value)}
        />
      </label>
      <label>
        Numéro d'assuré
        <input maxLength={50} value={numeroAssurance} onChange={(e) => setNumeroAssurance(e.target.value)} />
      </label>
      <label>
        Assuré depuis le
        <input type="date" value={assuranceDebut} onChange={(e) => setAssuranceDebut(e.target.value)} />
      </label>
      <label>
        Assuré jusqu'au
        <input
          type="date"
          min={assuranceDebut || undefined}
          value={assuranceFin}
          onChange={(e) => setAssuranceFin(e.target.value)}
        />
      </label>
      <label>
        Numéro de pension
        <input maxLength={50} value={numeroPension} onChange={(e) => setNumeroPension(e.target.value)} />
      </label>
      <label>
        Date de retraite fixée par la RH
        <input type="date" value={dateRetraitePrevue} onChange={(e) => setDateRetraitePrevue(e.target.value)} />
        <span className="discret petit">
          {calculee
            ? `Laissez vide pour garder la date calculée : ${dateFr(calculee)} (58 ans).`
            : 'Vide : calculée à 58 ans dès que la date de naissance est au dossier.'}
        </span>
      </label>
      <label>
        Observations
        <input maxLength={500} value={observations} onChange={(e) => setObservations(e.target.value)} />
      </label>
    </FormulaireRubrique>
  )
}
