import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client.ts'
import { CarteFiche, Ligne } from '../composants/Fiche.tsx'
import { Requis } from '../composants/Formulaire.tsx'
import { useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { CONTROLE_VIDE, JAUGE, LIBELLES_ETAT, POINTS, adressePhotos, corpsControle, type Controle, type EtatPoint, type PointControle, type SaisieControle } from './controles.ts'
import { envoyerFichiers } from './envoiFichiers.ts'
import { ChoixFichiers, FichiersJoints } from './FichiersJoints.tsx'
import { dateHeure } from './formats.ts'

/** Boutons à toucher, un seul choisi ; le navigateur exige une réponse. */
function Reponses({ nom, titre, choix, valeur, onChange }: {
  nom: string
  titre: string
  choix: [string, string][]
  valeur: string | null
  onChange: (v: string) => void
}) {
  return (
    <fieldset className="point-controle">
      <legend>
        {titre}
        <Requis />
      </legend>
      <div className="reponses-controle">
        {choix.map(([cle, libelle]) => (
          <label key={cle} className={cle === 'A_SIGNALER' ? 'reponse-alerte' : undefined}>
            <input type="radio" name={nom} required checked={valeur === cle} onChange={() => onChange(cle)} />
            <span>{libelle}</span>
          </label>
        ))}
      </div>
    </fieldset>
  )
}

/** Tour du véhicule : la jauge, puis une réponse par point. Au retour, `depart` rappelle ce qui était déjà abîmé. */
export function ChampsControle({ valeur, onChange, depart }: {
  valeur: SaisieControle
  onChange: (s: SaisieControle) => void
  depart?: Controle
}) {
  const repondre = (point: PointControle, r: Partial<{ etat: EtatPoint; remarque: string }>) => {
    const avant = valeur.reponses[point] ?? { etat: 'BON', remarque: '' }
    onChange({ ...valeur, reponses: { ...valeur.reponses, [point]: { ...avant, ...r } } })
  }
  return (
    <div className="pleine-largeur">
      <Reponses
        nom="jauge"
        titre="Carburant (jauge)"
        choix={JAUGE.map((l, i) => [String(i), l])}
        valeur={valeur.jauge == null ? null : String(valeur.jauge)}
        onChange={(v) => onChange({ ...valeur, jauge: Number(v) })}
      />
      {(Object.entries(POINTS) as [PointControle, string][]).map(([point, libelle]) => {
        const r = valeur.reponses[point]
        const connu = depart?.points.find((p) => p.point === point && p.etat === 'A_SIGNALER')
        return (
          <div key={point}>
            <Reponses
              nom={`point-${point}`}
              titre={libelle}
              choix={Object.entries(LIBELLES_ETAT)}
              valeur={r?.etat ?? null}
              onChange={(etat) => repondre(point, { etat: etat as EtatPoint, remarque: r?.remarque || connu?.remarque || '' })}
            />
            {connu && <p className="aide">Déjà signalé au départ : {connu.remarque}</p>}
            {r?.etat === 'A_SIGNALER' && (
              <label className="remarque-controle">
                <span>
                  {libelle} : ce qui ne va pas
                  <Requis />
                </span>
                <input required maxLength={300} value={r.remarque} onChange={(e) => repondre(point, { remarque: e.target.value })} />
              </label>
            )}
          </div>
        )
      })}
    </div>
  )
}

/** Avant de partir : le chauffeur fait le tour du véhicule et prend des photos. */
export function DialogueControleDepart({ demandeId, vehicule, onFermer, onFait }: {
  demandeId: number
  vehicule: string
  onFermer: () => void
  onFait: () => void
}) {
  const [saisie, setSaisie] = useState(CONTROLE_VIDE)
  const [photos, setPhotos] = useState<File[]>([])
  // Si une photo ne passe pas, un nouvel envoi reprend le contrôle déjà enregistré.
  const [fait, setFait] = useState<{ controle: Controle; envoyees: Set<File> } | null>(null)
  return (
    <FormulaireDialogue
      titre="Contrôle avant le départ"
      libelleEnvoi={fait ? 'Envoyer les photos' : 'Enregistrer le contrôle'}
      icone="valide"
      teinte="bleu"
      intro={`${vehicule}. Faites le tour du véhicule avant de partir. Ce que vous signalez va tout de suite à la logistique.`}
      onFermer={fait ? onFait : onFermer}
      envoyer={async () => {
        let suite = fait
        if (!suite) {
          const liste = await api.post<Controle[]>(`/api/vehicules/demandes/${demandeId}/controle-depart`, corpsControle(saisie))
          suite = { controle: liste[liste.length - 1], envoyees: new Set() }
          if (photos.length > 0) setFait(suite)
        }
        await envoyerFichiers(adressePhotos(suite.controle), photos, suite.envoyees)
        onFait()
      }}
    >
      {fait ? (
        <p className="alerte alerte-info">Le contrôle est enregistré. Il reste à envoyer les photos.</p>
      ) : (
        <>
          <ChampsControle valeur={saisie} onChange={setSaisie} />
          <p className="aide pleine-largeur">Le contrôle ne se modifie plus après l'enregistrement.</p>
        </>
      )}
      <ChoixFichiers libelle="Photos (les quatre côtés, et chaque dégât), 10 au plus" onChange={setPhotos} />
    </FormulaireDialogue>
  )
}

/** Ce qui ne va pas ; ce qui était bon au départ ressort. */
function Constats({ controle: c }: { controle: Controle }) {
  const problemes = c.points.filter((p) => p.etat === 'A_SIGNALER')
  if (problemes.length === 0) return <>Tout est bon</>
  return (
    <ul className="constats-controle">
      {problemes.map((p) => (
        <li key={p.point}>
          <strong>{POINTS[p.point]}</strong> : {p.remarque}{' '}
          {p.nouveau && <span className="pastille pastille-brique">Bon au départ</span>}
        </li>
      ))}
    </ul>
  )
}

/** État du véhicule au départ puis au retour, sur la fiche de la mission. */
export function ControlesDeLaMission({ demandeId, vehiculeId, terminee }: { demandeId: number; vehiculeId: number; terminee: boolean }) {
  const { donnees, recharger } = useDonnees<Controle[]>(`/api/vehicules/demandes/${demandeId}/controles`)
  if (!donnees) return null
  // Un contrôle fait sur un véhicule remplacé avant le départ ne concerne plus la mission.
  const actuels = donnees.filter((c) => c.vehiculeId === vehiculeId)
  const depart = actuels.find((c) => c.moment === 'DEPART')
  const retour = actuels.find((c) => c.moment === 'RETOUR')
  const carte = (titre: string, c: Controle | undefined, absent: string) => (
    <CarteFiche titre={titre} icone="valide" teinte={c?.points.some((p) => p.etat === 'A_SIGNALER') ? 'brique' : 'vert'} libre>
      {c ? (
        <>
          <dl>
            <Ligne libelle="Fait par">{`${c.auteur ?? ''}, le ${dateHeure(c.faitLe)}`}</Ligne>
            <Ligne libelle="Carburant">{JAUGE[c.jauge]}</Ligne>
            <Ligne libelle="État">
              <Constats controle={c} />
            </Ligne>
          </dl>
          {c.apresDepart && <p className="aide">Contrôle fait après l'heure de départ prévue.</p>}
          <FichiersJoints
            url={adressePhotos(c)}
            fichiers={c.photos}
            vide="Aucune photo."
            ajouter={c.photosOuvertes ? 'Ajouter des photos' : undefined}
            retirer={c.photosOuvertes}
            onChange={recharger}
          />
        </>
      ) : (
        <p className="discret">{absent}</p>
      )}
    </CarteFiche>
  )
  return (
    <div className="paire-controles">
      {carte('État au départ', depart, terminee ? "Aucun contrôle n'a été fait avant le départ : la comparaison est impossible." : 'Pas encore contrôlé.')}
      {(terminee || retour) && carte('État au retour', retour, 'Aucun contrôle enregistré au retour.')}
    </div>
  )
}

/** Derniers contrôles d'un véhicule, toutes missions confondues, sur sa fiche. */
export function ControlesDuVehicule({ vehiculeId }: { vehiculeId: number }) {
  const { donnees } = useDonnees<Controle[]>(`/api/vehicules/parc/${vehiculeId}/controles`)
  if (!donnees) return null
  return (
    <>
      <h3>État au départ et au retour</h3>
      {donnees.length === 0 ? (
        <p className="discret">Aucun contrôle enregistré.</p>
      ) : (
        <table className="tableau">
          <thead>
            <tr>
              <th>Contrôle</th>
              <th>Mission</th>
              <th>Fait par</th>
              <th>Carburant</th>
              <th>État</th>
              <th>Photos</th>
            </tr>
          </thead>
          <tbody>
            {donnees.map((c) => (
              <tr key={c.id}>
                <td>
                  {c.moment === 'DEPART' ? 'Départ' : 'Retour'}
                  <div className="discret">{dateHeure(c.faitLe)}</div>
                </td>
                <td>
                  <Link to={`/vehicules/demandes/${c.demandeId}`}>{c.destination}</Link>
                </td>
                <td>{c.auteur}</td>
                <td>{JAUGE[c.jauge]}</td>
                <td>
                  <Constats controle={c} />
                </td>
                <td>{c.photos.length || ''}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  )
}
