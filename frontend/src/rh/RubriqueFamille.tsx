import { useState, type ReactNode } from 'react'
import { api } from '../api/client.ts'
import { CarteFiche, Ligne } from '../composants/Fiche.tsx'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import ChampTelephone from './ChampTelephone.tsx'
import { ConfirmationRetrait, FormulaireRubrique } from './DialogueDossier.tsx'
import { LIBELLES_LIEN, LIENS_PENSION, age, type DroitsDossier, type LienProche, type ProcheVue } from './familleCarriere.ts'

/** Famille de l'agent : conjoint, enfants et autres proches. Le contact d'urgence est dans les coordonnées. */
export default function RubriqueFamille({
  agentId,
  droits,
  onDemande,
}: {
  agentId: number
  droits?: DroitsDossier
  /** Une demande de modification vient de partir (gestionnaire RH). */
  onDemande: () => void
}) {
  const url = `/api/rh/agents/${agentId}/proches`
  const { donnees: proches, erreur, recharger } = useDonnees<ProcheVue[]>(url)
  const [ouvert, setOuvert] = useState<ProcheVue | 'nouveau' | null>(null)
  const [aRetirer, setARetirer] = useState<ProcheVue | null>(null)
  const changer = droits?.modifier || droits?.proposer
  const aCharge = proches?.filter((p) => p.aCharge).length ?? 0

  return (
    <section aria-label="Famille" className="teinte-violet">
      <div className="barre-onglet">
        <h3>
          Famille
          {aCharge > 0 && (
            <span className="discret petit">
              {' '}
              {aCharge} personne{aCharge > 1 ? 's' : ''} à charge
            </span>
          )}
        </h3>
        {droits?.gerer && (
          <button className="secondaire" onClick={() => setOuvert('nouveau')}>
            Ajouter un proche
          </button>
        )}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {proches &&
        (proches.length === 0 ? (
          <div className="etat-vide">
            <strong>Aucun proche enregistré</strong>
            <span className="discret">Conjoint, enfants, parents, personnes à charge…</span>
          </div>
        ) : (
          <div className="grille-cartes">
            {proches.map((p) => (
              <CarteFiche
                key={p.id}
                titre={`${p.prenom} ${p.nom}`}
                icone="personne"
                teinte="violet"
                sousTitre={LIBELLES_LIEN[p.lien]}
              >
                <Ligne libelle="Naissance">
                  {p.dateNaissance && `${dateFr(p.dateNaissance)} (${age(p.dateNaissance, aujourdhuiIso())} ans)`}
                </Ligne>
                <Ligne libelle="Sexe">{p.sexe === 'F' ? 'Féminin' : p.sexe === 'M' ? 'Masculin' : null}</Ligne>
                <Ligne libelle="Téléphone">{p.telephone}</Ligne>
                <Ligne libelle="À charge">{p.aCharge ? 'Oui' : 'Non'}</Ligne>
                {p.beneficiairePension && <Ligne libelle="Pension">Bénéficiaire en cas de décès</Ligne>}
                {p.observations && <Ligne libelle="Observations">{p.observations}</Ligne>}
                {(changer || droits?.supprimer) && (
                  <Ligne libelle="Actions">
                    {changer && (
                      <button className="lien" onClick={() => setOuvert(p)}>
                        {droits?.modifier ? 'Modifier' : 'Demander une modification'}
                      </button>
                    )}{' '}
                    {droits?.supprimer && (
                      <button className="lien" onClick={() => setARetirer(p)}>
                        Retirer
                      </button>
                    )}
                  </Ligne>
                )}
              </CarteFiche>
            ))}
          </div>
        ))}
      {ouvert && (
        <FormulaireProche
          url={url}
          proche={ouvert === 'nouveau' ? undefined : ouvert}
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
          titre="Retirer ce proche ?"
          objet={`${aRetirer.prenom} ${aRetirer.nom} (${LIBELLES_LIEN[aRetirer.lien].toLowerCase()})`}
          onFermer={() => setARetirer(null)}
          retirer={async () => {
            await api.supprimer(`${url}/${aRetirer.id}`)
            setARetirer(null)
            recharger()
          }}
        >
          Ses informations seront effacées du dossier.
        </ConfirmationRetrait>
      )}
    </section>
  )
}

/** Saisie d'un proche ; aussi ouverte depuis « Paie et retraite » pour désigner un bénéficiaire. */
export function FormulaireProche({
  url,
  proche,
  demande,
  beneficiaire = false,
  titre,
  choix,
  onFermer,
  onFait,
}: {
  url: string
  proche?: ProcheVue
  demande: boolean
  /** Coche d'avance « Reçoit la pension ». */
  beneficiaire?: boolean
  titre?: string
  /** Champ placé en tête du formulaire. */
  choix?: ReactNode
  onFermer: () => void
  onFait: (demandee: boolean) => void
}) {
  const [lien, setLien] = useState<LienProche>(proche?.lien ?? 'CONJOINT')
  const [nom, setNom] = useState(proche?.nom ?? '')
  const [prenom, setPrenom] = useState(proche?.prenom ?? '')
  const [sexe, setSexe] = useState(proche?.sexe ?? '')
  const [dateNaissance, setDateNaissance] = useState(proche?.dateNaissance ?? '')
  const [telephone, setTelephone] = useState(proche?.telephone ?? '')
  const [aCharge, setACharge] = useState(proche?.aCharge ?? false)
  const [beneficiairePension, setBeneficiaire] = useState(beneficiaire || (proche?.beneficiairePension ?? false))
  const [incapacite, setIncapacite] = useState(proche?.incapacite ?? false)
  const [observations, setObservations] = useState(proche?.observations ?? '')
  const ayantDroit = LIENS_PENSION.includes(lien)

  // Envoie le proche, ou une demande de modification si l'agent connecté ne peut pas modifier lui-même.
  const envoyer = async (motif: string | null) => {
    const saisie = {
      lien,
      nom,
      prenom,
      sexe: sexe || null,
      dateNaissance: dateNaissance || null,
      telephone: telephone || null,
      aCharge,
      beneficiairePension: ayantDroit && beneficiairePension,
      incapacite: lien === 'ENFANT' && incapacite,
      observations: observations || null,
    }
    if (proche && demande) await api.post(`${url}/${proche.id}/demandes-modification`, { saisie, motif })
    else if (proche) await api.put(`${url}/${proche.id}?version=${proche.version}`, saisie)
    else await api.post(url, saisie)
    onFait(demande)
  }

  return (
    <FormulaireRubrique
      titre={
        titre ??
        (proche ? (demande ? 'Demander une modification du proche' : 'Modifier le proche') : 'Ajouter un proche')
      }
      libelle={proche ? 'Enregistrer' : 'Ajouter'}
      demande={demande}
      onFermer={onFermer}
      envoyer={envoyer}
    >
      <Intro icone="utilisateurs" teinte="violet">
        Conjoint, enfants, parents : ces informations ne sont vues que par l'agent et la RH. La personne à prévenir en cas
        d'urgence se note dans la fiche d'identité.
      </Intro>
      {choix}
      <label>
        Lien avec l'agent
        <select value={lien} onChange={(e) => setLien(e.target.value as LienProche)}>
          {Object.entries(LIBELLES_LIEN)
            .filter(([v]) => !beneficiaire || v === lien || LIENS_PENSION.includes(v as LienProche))
            .map(([v, l]) => (
            <option key={v} value={v}>
              {l}
            </option>
          ))}
        </select>
      </label>
      <label>
        <span>
          Nom <Requis />
        </span>
        <input required maxLength={100} value={nom} onChange={(e) => setNom(e.target.value)} />
      </label>
      <label>
        <span>
          Prénom <Requis />
        </span>
        <input required maxLength={100} value={prenom} onChange={(e) => setPrenom(e.target.value)} />
      </label>
      <label>
        Sexe
        <select value={sexe} onChange={(e) => setSexe(e.target.value)}>
          <option value="">Non renseigné</option>
          <option value="F">Féminin</option>
          <option value="M">Masculin</option>
        </select>
      </label>
      <label>
        Date de naissance
        <input type="date" max={aujourdhuiIso()} value={dateNaissance} onChange={(e) => setDateNaissance(e.target.value)} />
      </label>
      <ChampTelephone libelle="Téléphone" valeur={telephone} onChange={setTelephone} />
      <label className="case">
        <input type="checkbox" checked={aCharge} onChange={(e) => setACharge(e.target.checked)} />À la charge de l'agent
      </label>
      {lien === 'ENFANT' && (
        <label className="case">
          <input type="checkbox" checked={incapacite} onChange={(e) => setIncapacite(e.target.checked)} />
          Majeur en incapacité absolue de travailler (certificat médical)
        </label>
      )}
      {ayantDroit ? (
        <label className="case">
          <input type="checkbox" checked={beneficiairePension} onChange={(e) => setBeneficiaire(e.target.checked)} />
          Reçoit la pension en cas de décès de l'agent
        </label>
      ) : (
        <p className="discret petit">
          La pension ne peut aller qu'au conjoint marié et aux enfants (décret du 9 octobre 2015, art. 12).
        </p>
      )}
      <label>
        Observations
        <input maxLength={300} value={observations} onChange={(e) => setObservations(e.target.value)} />
      </label>
    </FormulaireRubrique>
  )
}
