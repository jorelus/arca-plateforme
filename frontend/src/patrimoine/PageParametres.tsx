import { useState } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { useDonnees } from '../composants/outils.ts'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import { FormulaireDialogue } from './DialoguesBien.tsx'
import { LIBELLES_DOMAINE, type Categorie, type Domaine, type Lieu } from './types.ts'

/** Texte nettoyé ; un texte vide devient null. */
const vide = (v: string) => (v.trim() === '' ? null : v.trim())

/** Catégories de biens (INF-11, D-25) et lieux. */
export default function PageParametres() {
  const { aPermission } = useAuth()
  const [version, setVersion] = useState(0)
  const { donnees: categories, erreur } = useDonnees<Categorie[]>(`/api/patrimoine/categories?v=${version}`)
  const { donnees: lieux } = useDonnees<Lieu[]>(`/api/patrimoine/lieux?v=${version}`)
  const [categorie, setCategorie] = useState<Categorie | 'nouvelle' | null>(null)
  const [lieu, setLieu] = useState<Lieu | 'nouveau' | null>(null)
  const peut = (d: Domaine) => aPermission(d === 'INFORMATIQUE' ? 'PATRIMOINE_INFORMATIQUE_GERER' : 'PATRIMOINE_LOGISTIQUE_GERER')
  const fait = () => {
    setCategorie(null)
    setLieu(null)
    setVersion((v) => v + 1)
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Catégories et lieux</h1>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      <div className="titre-page">
        <h2>Catégories</h2>
        <button className="secondaire" onClick={() => setCategorie('nouvelle')}>
          Nouvelle catégorie
        </button>
      </div>
      <table className="tableau">
        <thead>
          <tr>
            <th>Code</th>
            <th>Libellé</th>
            <th>Géré par</th>
            <th>Fiche informatique</th>
            <th>État</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {categories?.map((c) => (
            <tr key={c.id}>
              <td>{c.code}</td>
              <td>{c.libelle}</td>
              <td>{LIBELLES_DOMAINE[c.domaine]}</td>
              <td>{c.champsInformatiques ? 'Oui' : 'Non'}</td>
              <td>{c.actif ? 'Active' : 'Retirée'}</td>
              <td>
                {peut(c.domaine) && (
                  <button className="lien" onClick={() => setCategorie(c)}>
                    Modifier
                  </button>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="aide">Le code de la catégorie entre dans les numéros générés (ARCA-INF-2026-0001).</p>

      <div className="titre-page">
        <h2>Lieux</h2>
        <button className="secondaire" onClick={() => setLieu('nouveau')}>
          Nouveau lieu
        </button>
      </div>
      <table className="tableau">
        <thead>
          <tr>
            <th>Lieu</th>
            <th>Bâtiment</th>
            <th>Étage</th>
            <th>État</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {lieux?.map((l) => (
            <tr key={l.id}>
              <td>{l.libelle}</td>
              <td>{l.batiment}</td>
              <td>{l.etage}</td>
              <td>{l.actif ? 'Ouvert' : 'Fermé'}</td>
              <td>
                <button className="lien" onClick={() => setLieu(l)}>
                  Modifier
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {categorie && (
        <DialogueCategorie
          categorie={categorie === 'nouvelle' ? null : categorie}
          domaines={(Object.keys(LIBELLES_DOMAINE) as Domaine[]).filter(peut)}
          onFermer={() => setCategorie(null)}
          onFait={fait}
        />
      )}
      {lieu && <DialogueLieu lieu={lieu === 'nouveau' ? null : lieu} onFermer={() => setLieu(null)} onFait={fait} />}
    </section>
  )
}

/** Ajout ou modification d'une catégorie de biens. */
function DialogueCategorie({
  categorie,
  domaines,
  onFermer,
  onFait,
}: {
  categorie: Categorie | null
  domaines: Domaine[]
  onFermer: () => void
  onFait: () => void
}) {
  const [code, setCode] = useState(categorie?.code ?? '')
  const [libelle, setLibelle] = useState(categorie?.libelle ?? '')
  const [domaine, setDomaine] = useState<Domaine>(categorie?.domaine ?? domaines[0] ?? 'LOGISTIQUE')
  const [informatique, setInformatique] = useState(categorie?.champsInformatiques ?? false)
  const [actif, setActif] = useState(categorie?.actif ?? true)
  return (
    <FormulaireDialogue
      titre={categorie ? `Catégorie ${categorie.code}` : 'Nouvelle catégorie'}
      onFermer={onFermer}
      icone="etiquette"
      teinte="bleu"
      intro="Le code de la catégorie sert de préfixe aux numéros d'inventaire générés."
      envoyer={async () => {
        const corps = {
          code: code.trim(),
          libelle: libelle.trim(),
          domaine,
          champsInformatiques: informatique,
          actif,
          version: categorie?.version ?? null,
        }
        if (categorie) await api.put(`/api/patrimoine/categories/${categorie.id}`, corps)
        else await api.post('/api/patrimoine/categories', corps)
        onFait()
      }}
    >
      <label>
        Code (lettres, 2 à 10)
        <input value={code} required onChange={(e) => setCode(e.target.value.toUpperCase())} />
      </label>
      <label>
        Libellé
        <input value={libelle} required onChange={(e) => setLibelle(e.target.value)} />
      </label>
      <label>
        Géré par
        <select value={domaine} onChange={(e) => setDomaine(e.target.value as Domaine)} disabled={!!categorie}>
          {(categorie ? [categorie.domaine] : domaines).map((d) => (
            <option key={d} value={d}>
              {LIBELLES_DOMAINE[d]}
            </option>
          ))}
        </select>
      </label>
      <label className="case">
        <input type="checkbox" checked={informatique} onChange={(e) => setInformatique(e.target.checked)} />
        Fiche informatique (réseau, système, processeur…)
      </label>
      {categorie && (
        <label className="case">
          <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
          Catégorie active
        </label>
      )}
    </FormulaireDialogue>
  )
}

/** Ajout ou modification d'un lieu. */
function DialogueLieu({ lieu, onFermer, onFait }: { lieu: Lieu | null; onFermer: () => void; onFait: () => void }) {
  const [libelle, setLibelle] = useState(lieu?.libelle ?? '')
  const [batiment, setBatiment] = useState(lieu?.batiment ?? '')
  const [etage, setEtage] = useState(lieu?.etage ?? '')
  const [directionId, setDirectionId] = useState<number | null>(lieu?.directionId ?? null)
  const [actif, setActif] = useState(lieu?.actif ?? true)
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/organigramme')
  return (
    <FormulaireDialogue
      titre={lieu ? `Lieu ${lieu.libelle}` : 'Nouveau lieu'}
      onFermer={onFermer}
      icone="lieu"
      teinte="violet"
      intro="Un lieu (bureau, salle, entrepôt) où l'on peut ranger ou affecter un bien."
      envoyer={async () => {
        const corps = {
          libelle: libelle.trim(),
          batiment: vide(batiment),
          etage: vide(etage),
          directionId,
          actif,
          version: lieu?.version ?? null,
        }
        if (lieu) await api.put(`/api/patrimoine/lieux/${lieu.id}`, corps)
        else await api.post('/api/patrimoine/lieux', corps)
        onFait()
      }}
    >
      <label>
        Lieu (bureau, salle…)
        <input value={libelle} required onChange={(e) => setLibelle(e.target.value)} />
      </label>
      <div className="grille-2">
        <label>
          Bâtiment
          <input value={batiment} onChange={(e) => setBatiment(e.target.value)} />
        </label>
        <label>
          Étage
          <input value={etage} onChange={(e) => setEtage(e.target.value)} />
        </label>
      </div>
      {entites && (
        <ChoixEntite
          libelle="Occupé par"
          entites={entites}
          valeur={directionId}
          onChange={setDirectionId}
          videAutorise
          libelleVide="Commun"
        />
      )}
      {lieu && (
        <label className="case">
          <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
          Lieu ouvert
        </label>
      )}
    </FormulaireDialogue>
  )
}
