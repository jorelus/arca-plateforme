import { useState } from 'react'
import { api } from '../api/client.ts'
import { CarteFiche, Ligne } from '../composants/Fiche.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { FormulaireRubrique } from './DialogueDossier.tsx'
import { FormulaireProche } from './RubriqueFamille.tsx'
import type { FicheProtection, ProtectionVue } from './disciplineProtection.ts'
import { LIBELLES_LIEN, LIENS_PENSION, conditionPension, type DroitsDossier, type ProcheVue } from './familleCarriere.ts'
import { LIBELLES_CATEGORIE_PIECE, type CategoriePiece, type EtatCivil, type PieceVue } from './types.ts'

/** Assurance santé et pension de retraite, selon le décret du 9 octobre 2015 ; aucun montant n'est calculé. */
export default function RubriqueProtection({
  agentId,
  etatCivil,
  pieces,
  droits,
  onDemande,
}: {
  agentId: number
  etatCivil: EtatCivil | null
  /** Pièces du dossier, pour savoir ce qui manque à la demande de pension. */
  pieces: PieceVue[] | null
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
                  <strong>{dateFr(prevue)}</strong> {f?.dateRetraitePrevue ? '(fixée par la RH)' : '(58 ans et 60 mois cotisés)'}
                </>
              )}
            </Ligne>
            {f?.dateRetraitePrevue && p.retraiteNormaleLe && (
              <Ligne libelle="Date du décret">{dateFr(p.retraiteNormaleLe)} (58 ans et 60 mois cotisés)</Ligne>
            )}
            {p.pensionConcernee && p.age58Le !== p.retraiteNormaleLe && (
              <Ligne libelle="58 ans">{p.age58Le && dateFr(p.age58Le)}</Ligne>
            )}
            {!p.pensionConcernee && (
              <Ligne libelle="Pension">Le décret vise les fonctionnaires et les contractuels, pas ce statut</Ligne>
            )}
            {p.retraiteAnticipeeLe && p.retraiteNormaleLe && p.retraiteAnticipeeLe < p.retraiteNormaleLe && (
              <Ligne libelle="Départ anticipé">
                Au choix de l'agent, dès le {dateFr(p.retraiteAnticipeeLe)}
                {f?.retraiteAnticipeeDemandeeLe && ` ; demandé le ${dateFr(f.retraiteAnticipeeDemandeeLe)}`}
              </Ligne>
            )}
            {p.pensionConcernee && (
              <Ligne libelle="Mois cotisés">
                {p.moisCotises >= 60
                  ? `${p.moisCotises} sur 60 demandés`
                  : `${p.moisCotises} sur 60 demandés, atteints le ${dateFr(p.soixanteMoisLe!)}`}
              </Ligne>
            )}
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
                <span>
                  {x.prenom} {x.nom}
                </span>{' '}
                <span className="discret petit">{conditionPension(x, etatCivil, aujourdhuiIso())}</span>{' '}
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
          {p.pensionConcernee && pieces && (
            <CarteFiche
              titre="Demande de pension"
              icone="dossier"
              teinte="bleu"
              sousTitre="Pièces à réunir (art. 8)"
            >
              {piecesPension(etatCivil).map((c) => (
                <Ligne key={c} libelle={LIBELLES_CATEGORIE_PIECE[c]}>
                  {pieces.some((x) => x.categorie === c) ? 'Au dossier' : 'À déposer dans « Pièces »'}
                </Ligne>
              ))}
              <Ligne libelle="Deux photos d'identité">Récentes, à joindre à la demande</Ligne>
            </CarteFiche>
          )}
          {f?.observations && (
            <CarteFiche titre="Observations" icone="commentaire" teinte="ambre" className="pleine" libre>
              <p>{f.observations}</p>
            </CarteFiche>
          )}
        </div>
      )}
      {p && !p.masquee && (
        <p className="discret">
          {p.pensionConcernee && !p.retraiteNormaleLe && 'La date de naissance manque au dossier : la retraite ne peut pas être calculée. '}
          Décret du 9 octobre 2015 : pension à 58 ans avec au moins 60 mois cotisés (art. 4). Entre 55 et 58 ans, l'agent
          peut choisir une rente anticipée, réduite de 1 % par année manquante, 3 % au plus (art. 2 et 19). À 58 ans sans
          60 mois cotisés, ses cotisations lui sont remboursées s'il quitte ses fonctions (art. 30). L'ARCA adresse la
          demande au Ministère de l'Économie et des Finances (art. 7). Les mois cotisés sont comptés depuis l'entrée à
          l'ARCA, sans les disponibilités : à vérifier sur les relevés de cotisation.
        </p>
      )}
      {beneficiaire && (
        <FormulaireBeneficiaire
          url={`/api/rh/agents/${agentId}/proches`}
          beneficiaire={beneficiaire === 'nouveau' ? undefined : beneficiaire}
          candidats={changer ? (proches?.filter((x) => !x.beneficiairePension && LIENS_PENSION.includes(x.lien)) ?? []) : []}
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

/** Pièces du dossier demandées pour la pension (art. 8) ; l'acte de mariage seulement pour un agent marié. */
function piecesPension(etatCivil: EtatCivil | null): CategoriePiece[] {
  return [
    'ACTE_NAISSANCE',
    ...(etatCivil === 'MARIE' ? (['ACTE_MARIAGE'] as const) : []),
    'ATTESTATION',
    'CARTE_FISCALE',
    'IDENTITE',
  ]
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
  const [moisCotisesAilleurs, setMoisAilleurs] = useState(fiche?.moisCotisesAilleurs?.toString() ?? '')
  const [moisSansCotisation, setMoisSans] = useState(fiche?.moisSansCotisation?.toString() ?? '')
  const [retraiteAnticipeeDemandeeLe, setDemandeeLe] = useState(fiche?.retraiteAnticipeeDemandeeLe ?? '')
  const [observations, setObservations] = useState(fiche?.observations ?? '')

  const envoyer = async (motif: string | null) => {
    const saisie = {
      assureur: assureur || null,
      numeroAssurance: numeroAssurance || null,
      assuranceDebut: assuranceDebut || null,
      assuranceFin: assuranceFin || null,
      numeroPension: numeroPension || null,
      dateRetraitePrevue: dateRetraitePrevue || null,
      moisCotisesAilleurs: moisCotisesAilleurs === '' ? null : Number(moisCotisesAilleurs),
      moisSansCotisation: moisSansCotisation === '' ? null : Number(moisSansCotisation),
      retraiteAnticipeeDemandeeLe: retraiteAnticipeeDemandeeLe || null,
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
        Mois cotisés dans une autre institution publique
        <input type="number" min={0} max={720} value={moisCotisesAilleurs} onChange={(e) => setMoisAilleurs(e.target.value)} />
        <span className="discret petit">Avant l'ARCA, d'après l'attestation de carrière.</span>
      </label>
      <label>
        Mois sans cotisation à l'ARCA
        <input type="number" min={0} max={720} value={moisSansCotisation} onChange={(e) => setMoisSans(e.target.value)} />
        <span className="discret petit">Les disponibilités de la carrière sont déjà déduites.</span>
      </label>
      <label>
        Retraite anticipée demandée par l'agent le
        <input
          type="date"
          max={aujourdhuiIso()}
          value={retraiteAnticipeeDemandeeLe}
          onChange={(e) => setDemandeeLe(e.target.value)}
        />
        <span className="discret petit">Seulement pour un départ entre 55 et 58 ans : c'est l'agent qui choisit.</span>
      </label>
      <label>
        Date de retraite fixée par la RH
        <input type="date" value={dateRetraitePrevue} onChange={(e) => setDateRetraitePrevue(e.target.value)} />
        <span className="discret petit">
          {calculee
            ? `Laissez vide pour garder la date calculée : ${dateFr(calculee)} (58 ans et 60 mois cotisés).`
            : 'Vide : calculée dès que la date de naissance est au dossier, pour un fonctionnaire ou un contractuel.'}
        </span>
      </label>
      <label>
        Observations
        <input maxLength={500} value={observations} onChange={(e) => setObservations(e.target.value)} />
      </label>
    </FormulaireRubrique>
  )
}
