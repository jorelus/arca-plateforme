import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { NoteRequis, Requis, Section } from '../composants/Formulaire.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import { useEnvoiFactures } from '../composants/useEnvoiFactures.tsx'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import type { Categorie, FicheBien, Lieu, StatutBien } from './types.ts'

/** Champs de texte du formulaire, tous gardés sous forme de texte pendant la saisie. */
const CHAMPS = [
  'numeroInventaire',
  'designation',
  'marque',
  'modele',
  'numeroSerie',
  'dateAchat',
  'fournisseur',
  'valeurAchat',
  'finGarantie',
  'observations',
  'nomReseau',
  'adresseMac',
  'systemeExploitation',
  'processeur',
  'memoire',
  'stockage',
] as const
type Saisie = Record<(typeof CHAMPS)[number], string>

function initiale(b?: FicheBien): Saisie {
  return Object.fromEntries(CHAMPS.map((c) => [c, b?.[c] == null ? '' : String(b[c])])) as Saisie
}

/** Création ou modification d'un bien (INF-01) ; numéro généré s'il est laissé vide. */
export default function FormulaireBien({
  bien,
  onFermer,
  onEnregistre,
}: {
  bien?: FicheBien
  onFermer: () => void
  onEnregistre: (b: FicheBien) => void
}) {
  const [s, setS] = useState<Saisie>(initiale(bien))
  const [categorieId, setCategorieId] = useState<number | null>(bien?.categorieId ?? null)
  const [lieuId, setLieuId] = useState<number | null>(bien?.lieuId ?? null)
  const [directionId, setDirectionId] = useState<number | null>(bien?.directionId ?? null)
  const [statut, setStatut] = useState<StatutBien>(bien?.statut ?? 'EN_SERVICE')
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)
  const facture = useEnvoiFactures<FicheBien>((b) => `/api/patrimoine/biens/${b.id}/factures`)
  const { donnees: categories } = useDonnees<Categorie[]>('/api/patrimoine/categories')
  const { donnees: lieux } = useDonnees<Lieu[]>('/api/patrimoine/lieux')
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/organigramme')
  const categorie = categories?.find((c) => c.id === categorieId)
  const informatique = categorie?.champsInformatiques ?? false

  // Champ lié à la saisie.
  const champ = (cle: keyof Saisie, libelle: string, type = 'text', requis = false) => (
    <label>
      <span>
        {libelle}
        {requis && <Requis />}
      </span>
      <input
        type={type}
        step={type === 'number' ? '0.01' : undefined}
        value={s[cle]}
        required={requis}
        onChange={(e) => setS({ ...s, [cle]: e.target.value })}
      />
    </label>
  )

  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setEnCours(true)
    const corps = {
      ...Object.fromEntries(Object.entries(s).map(([k, v]) => [k, v.trim() === '' ? null : v.trim()])),
      categorieId,
      lieuId,
      directionId,
      statut: bien ? statut : null,
      version: bien?.version ?? null,
    }
    try {
      const b = bien
        ? await api.put<FicheBien>(`/api/patrimoine/biens/${bien.id}`, corps)
        : await facture.envoyer(() => api.post<FicheBien>('/api/patrimoine/biens', corps))
      onEnregistre(b)
    } catch (ex) {
      setErreur(messageErreur(ex))
    } finally {
      setEnCours(false)
    }
  }

  // Bien déjà inscrit dont la facture n'est pas passée : fermer ouvre sa fiche au lieu d'abandonner la saisie.
  const fermer = () => (facture.achat ? onEnregistre(facture.achat) : onFermer())

  return (
    <Dialogue titre={bien ? `Modifier ${bien.numeroInventaire}` : 'Nouveau bien'} onFermer={fermer} grande>
      <form onSubmit={enregistrer}>
        {facture.reste ?? (
          <>
            <NoteRequis />
            <Section titre="Identification" icone="etiquette" teinte="bleu" description="Ce qui distingue le bien et permet de le retrouver.">
              {!bien && (
                <div className="pleine-largeur">
                  {champ('numeroInventaire', "Numéro d'inventaire")}
                  <p className="aide">Laissez vide pour un bien neuf : la plateforme génère le numéro.</p>
                </div>
              )}
              <label>
                <span>
                  Catégorie
                  <Requis />
                </span>
                <select
                  value={categorieId ?? ''}
                  required
                  onChange={(e) => setCategorieId(e.target.value === '' ? null : Number(e.target.value))}
                >
                  <option value="">— Choisir —</option>
                  {categories
                    ?.filter((c) => c.actif || c.id === bien?.categorieId)
                    .map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.libelle} ({c.code})
                      </option>
                    ))}
                </select>
              </label>
              {champ('designation', 'Désignation', 'text', true)}
              {champ('marque', 'Marque')}
              {champ('modele', 'Modèle')}
              {champ('numeroSerie', 'Numéro de série')}
            </Section>
            <Section titre="Acquisition" icone="argent" teinte="vert" description="Achat et garantie, pour le suivi des échéances.">
              {champ('dateAchat', "Date d'achat", 'date')}
              {champ('valeurAchat', "Valeur d'achat (HTG)", 'number')}
              {champ('fournisseur', 'Fournisseur')}
              {champ('finGarantie', 'Fin de garantie', 'date')}
              {!bien && facture.champ}
            </Section>
            <Section titre="Emplacement" icone="lieu" teinte="violet" description="Où se trouve le bien et quel service le gère.">
              <label>
                Lieu
                <select value={lieuId ?? ''} onChange={(e) => setLieuId(e.target.value === '' ? null : Number(e.target.value))}>
                  <option value="">—</option>
                  {lieux
                    ?.filter((l) => l.actif || l.id === bien?.lieuId)
                    .map((l) => (
                      <option key={l.id} value={l.id}>
                        {l.libelle}
                      </option>
                    ))}
                </select>
              </label>
              {entites && (
                <ChoixEntite
                  libelle="Service gestionnaire"
                  entites={entites}
                  valeur={directionId}
                  onChange={setDirectionId}
                  videAutorise
                  libelleVide="Mon service"
                />
              )}
              {bien && bien.statut !== 'REFORME' && (
                <label>
                  État
                  <select value={statut} onChange={(e) => setStatut(e.target.value as StatutBien)}>
                    <option value="EN_SERVICE">En service</option>
                    <option value="EN_REPARATION">En réparation</option>
                  </select>
                </label>
              )}
              <label className="pleine-largeur">
                Observations
                <textarea value={s.observations} onChange={(e) => setS({ ...s, observations: e.target.value })} />
              </label>
            </Section>
            {informatique && (
              <Section
                titre="Caractéristiques informatiques"
                icone="puce"
                teinte="sarcelle"
                description="Pour retrouver l'appareil sur le réseau et suivre sa configuration."
              >
                {champ('nomReseau', 'Nom sur le réseau')}
                {champ('adresseMac', 'Adresse MAC')}
                {champ('systemeExploitation', "Système d'exploitation")}
                {champ('processeur', 'Processeur')}
                {champ('memoire', 'Mémoire')}
                {champ('stockage', 'Stockage')}
              </Section>
            )}
          </>
        )}
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={fermer}>
            {facture.reste ? 'Plus tard' : 'Annuler'}
          </button>
          <button type="submit" disabled={enCours}>
            {enCours ? 'Enregistrement…' : facture.reste ? 'Envoyer la facture' : 'Enregistrer'}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}
