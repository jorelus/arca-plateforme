import { useState } from 'react'
import { api } from '../api/client.ts'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { useAccesVehicules } from './acces.ts'
import { Champ, Choix, Texte } from './Champs.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { enPlage, htg, nombreDeBons, texte } from './formats.ts'
import { useFacture } from './useFacture.tsx'
import { VALEURS_BONS, type BonSitue, type ControleBons, type PlageBons, type SituationBons } from './types.ts'

/** Valeurs des bons, pour la liste de choix. */
const VALEURS = Object.fromEntries(VALEURS_BONS.map((v) => [String(v), htg(v)]))
/** Libellé et couleur de l'état d'un bon. */
const ETATS = {
  AU_STOCK: { libelle: 'Au stock', teinte: 'pastille-verte' },
  REMIS: { libelle: 'Remis', teinte: 'pastille-bleue' },
  DONNE: { libelle: 'Donné', teinte: 'pastille-bleue' },
  PERDU: { libelle: 'Perdu', teinte: 'pastille-brique' },
}

type Fenetre = { nom: 'achat' } | { nom: 'controle' } | { nom: 'perte'; bon: BonSitue } | { nom: 'retrouve'; bon: BonSitue } | { nom: 'suppression'; id: number }

/** Bons achetés par la logistique, avec leurs numéros de série : ce qui reste, chez qui sont les autres, et ceux qui sont perdus. */
export default function StockBons() {
  const { gerer } = useAccesVehicules()
  const { donnees: s, erreur, recharger } = useDonnees<SituationBons>('/api/vehicules/stock-bons')
  const [fenetre, setFenetre] = useState<Fenetre | null>(null)
  const [tour, setTour] = useState(0)
  const suite = {
    onFermer: () => setFenetre(null),
    onFait: () => {
      setFenetre(null)
      setTour(tour + 1)
      recharger()
    },
  }
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!s) return <p className="chargement">Chargement…</p>
  const vide = s.lots.length === 0
  return (
    <>
      {gerer && (
        <div className="barre-actions">
          <button onClick={() => setFenetre({ nom: 'achat' })}>Enregistrer un achat de bons</button>
          {!vide && (
            <button className="secondaire" onClick={() => setFenetre({ nom: 'controle' })}>
              Contrôler le coffre
            </button>
          )}
        </div>
      )}
      {vide && (
        <div className="etat-vide">
          <strong>Aucun achat de bons enregistré.</strong>
          <p>
            Commencez par les bons que vous avez aujourd'hui. Dès qu'une valeur est enregistrée, SIGA suit chaque numéro et refuse de remettre plus
            de bons qu'il n'en reste.
          </p>
        </div>
      )}
      {!vide && (
        <>
          <Recherche key={tour} gerer={gerer} ouvrir={setFenetre} />
          <h2>Ce qu'il reste</h2>
          <table className="tableau">
            <thead>
              <tr>
                {['Valeur', 'Achetés', 'Au stock', 'Remis, pas encore donnés', 'Donnés au chauffeur', 'Perdus'].map((c, i) => (
                  <th key={c} className={i ? 'nombre' : undefined}>
                    {c}
                  </th>
                ))}
                <th>Numéros au stock</th>
              </tr>
            </thead>
            <tbody>
              {s.totaux.map((t) => (
                <tr key={t.valeur}>
                  <th scope="row">{htg(t.valeur)}</th>
                  <td className="nombre">{t.achetes}</td>
                  <td className="nombre">
                    <strong>{t.auStock}</strong>
                    <div className="discret">{htg(t.auStock * t.valeur)}</div>
                  </td>
                  <td className="nombre">{t.remis}</td>
                  <td className="nombre">{t.donnes}</td>
                  <td className="nombre">{t.perdus > 0 ? <span className="pastille pastille-brique">{t.perdus}</span> : 0}</td>
                  <td>{s.auStock.filter((p) => p.valeur === t.valeur).map(enPlage).join(', ')}</td>
                </tr>
              ))}
            </tbody>
          </table>

          <h2>Bons remis, pas encore donnés au chauffeur</h2>
          {s.detenteurs.length === 0 ? (
            <p className="discret">Aucun bon.</p>
          ) : (
            <table className="tableau">
              <thead>
                <tr>
                  <th>Direction, service ou personne</th>
                  <th className="nombre">Montant</th>
                  <th>Numéros</th>
                </tr>
              </thead>
              <tbody>
                {s.detenteurs.map((d) => (
                  <tr key={d.nom}>
                    <td>{d.nom}</td>
                    <td className="nombre">{htg(d.plages.reduce((t, p) => t + p.valeur * p.nombre, 0))}</td>
                    <td>
                      <NumerosDeBons plages={d.plages} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}

          <h2>Bons perdus</h2>
          {s.perdus.length === 0 ? <p className="discret">Aucun bon perdu.</p> : <ListeSitues bons={s.perdus} gerer={gerer} ouvrir={setFenetre} />}

          <h2>Achats</h2>
          <table className="tableau">
            <thead>
              <tr>
                <th>Date</th>
                <th>Bons</th>
                <th>Numéros</th>
                <th>Fournisseur</th>
                <th className="nombre">Montant</th>
                <th className="nombre">Encore au stock</th>
                {gerer && <th />}
              </tr>
            </thead>
            <tbody>
              {s.lots.map((l) => (
                <tr key={l.id}>
                  <td>{dateFr(l.dateAchat)}</td>
                  <td>
                    {l.nombre} × {htg(l.valeur)}
                    {l.observations && <div className="discret">{l.observations}</div>}
                  </td>
                  <td>{enPlage(l)}</td>
                  <td>
                    {l.fournisseur}
                    {l.facture && <div className="discret">Facture {l.facture}</div>}
                  </td>
                  <td className="nombre">{htg(l.nombre * l.valeur)}</td>
                  <td className="nombre">{l.auStock}</td>
                  {gerer && (
                    <td>
                      {l.auStock === l.nombre && (
                        <button className="lien" onClick={() => setFenetre({ nom: 'suppression', id: l.id })}>
                          Supprimer
                        </button>
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}
      {fenetre?.nom === 'achat' && <DialogueAchat {...suite} />}
      {fenetre?.nom === 'controle' && <DialogueControle {...suite} />}
      {fenetre?.nom === 'perte' && <DialoguePerte bon={fenetre.bon} {...suite} />}
      {fenetre?.nom === 'retrouve' && (
        <DialogueConfirmation
          titre={`Bon n° ${fenetre.bon.numero} retrouvé`}
          message={`Le bon de ${htg(fenetre.bon.valeur)} retourne là où il était avant sa perte.`}
          bouton="Marquer comme retrouvé"
          url={`/api/vehicules/stock-bons/numeros/${fenetre.bon.id}/retrouve`}
          {...suite}
        />
      )}
      {fenetre?.nom === 'suppression' && (
        <DialogueConfirmation
          titre="Supprimer cet achat"
          message="Aucun de ces bons n'a encore servi. Ils disparaissent du stock."
          bouton="Supprimer"
          url={`/api/vehicules/stock-bons/achats/${fenetre.id}`}
          suppression
          {...suite}
        />
      )}
    </>
  )
}

/** Numéros par valeur, sur une ligne chacune. */
export function NumerosDeBons({ plages }: { plages?: PlageBons[] }) {
  const valeurs = [...new Set((plages ?? []).map((p) => p.valeur))]
  return valeurs.map((v) => (
    <div key={v} className="discret">
      {htg(v)} : n° {plages!.filter((p) => p.valeur === v).map(enPlage).join(', ')}
    </div>
  ))
}

/** Recherche d'un bon par son numéro. */
function Recherche({ gerer, ouvrir }: { gerer: boolean; ouvrir: (f: Fenetre) => void }) {
  const [q, setQ] = useState('')
  const [cherche, setCherche] = useState('')
  const { donnees, erreur } = useDonnees<BonSitue[]>(cherche ? `/api/vehicules/stock-bons/numeros?q=${encodeURIComponent(cherche)}` : null)
  return (
    <>
      <form
        className="filtres"
        onSubmit={(e) => {
          e.preventDefault()
          setCherche(q.trim())
        }}
      >
        <Champ libelle="Où est le bon n°" maxLength={30} valeur={q} onChange={setQ} />
        <button className="secondaire bouton-filtre">Chercher</button>
      </form>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {cherche && donnees?.length === 0 && <p className="alerte alerte-info">Aucun bon ne porte le n° {cherche}.</p>}
      {cherche && donnees && donnees.length > 0 && <ListeSitues bons={donnees} gerer={gerer} ouvrir={ouvrir} />}
    </>
  )
}

/** Bons trouvés, avec l'endroit où ils sont. */
function ListeSitues({ bons, gerer, ouvrir }: { bons: BonSitue[]; gerer: boolean; ouvrir: (f: Fenetre) => void }) {
  return (
    <table className="tableau">
      <thead>
        <tr>
          <th>Numéro</th>
          <th>Valeur</th>
          <th>État</th>
          <th>Où il est</th>
          {gerer && <th />}
        </tr>
      </thead>
      <tbody>
        {bons.map((b) => (
          <tr key={b.id}>
            <td>{b.numero}</td>
            <td>{htg(b.valeur)}</td>
            <td>
              <span className={`pastille ${ETATS[b.etat].teinte}`}>{ETATS[b.etat].libelle}</span>
            </td>
            <td>{b.lieu}</td>
            {gerer && (
              <td>
                {b.etat === 'PERDU' ? (
                  <button className="lien" onClick={() => ouvrir({ nom: 'retrouve', bon: b })}>
                    Retrouvé
                  </button>
                ) : (
                  <button className="lien" onClick={() => ouvrir({ nom: 'perte', bon: b })}>
                    Déclarer perdu
                  </button>
                )}
              </td>
            )}
          </tr>
        ))}
      </tbody>
    </table>
  )
}

interface Suite {
  onFermer: () => void
  onFait: () => void
}

/** Enregistrement d'un achat de bons. */
function DialogueAchat({ onFermer, onFait }: Suite) {
  const [valeur, setValeur] = useState('')
  const [f, setF] = useState({ premier: '', dernier: '', dateAchat: aujourdhuiIso(), fournisseur: '', facture: '', observations: '' })
  // Relie un champ du formulaire à sa valeur.
  const champ = (cle: keyof typeof f) => ({ valeur: f[cle], onChange: (x: string) => setF({ ...f, [cle]: x }) })
  const facture = useFacture('BONS')
  const n = nombreDeBons(f.premier, f.dernier)
  return (
    <FormulaireDialogue
      titre="Enregistrer un achat de bons"
      icone="carburant"
      teinte="ambre"
      intro="Recopiez le premier et le dernier numéro d'un paquet. Faites un achat par valeur."
      libelleEnvoi={facture.reste ? 'Envoyer la facture' : undefined}
      onFermer={facture.reste ? onFait : onFermer}
      envoyer={async () => {
        await facture.envoyer(() =>
          api.post<{ id: number }>('/api/vehicules/stock-bons/achats', {
            valeur: Number(valeur),
            premier: f.premier,
            dernier: f.dernier,
            dateAchat: f.dateAchat,
            fournisseur: texte(f.fournisseur),
            facture: texte(f.facture),
            observations: texte(f.observations),
          }),
        )
        onFait()
      }}
    >
      {facture.reste ?? (
        <>
          <Choix libelle="Valeur de chaque bon" vide="— Choisir —" valeur={valeur} onChange={setValeur} libelles={VALEURS} />
          <Champ libelle="Premier numéro" required maxLength={30} {...champ('premier')} />
          <Champ libelle="Dernier numéro" required maxLength={30} {...champ('dernier')} />
          <p role="status">
            {n != null && (
              <>
                <strong>{n} bons</strong>
                {valeur && `, pour ${htg(n * Number(valeur))}`}
              </>
            )}
          </p>
          <Champ libelle="Date d'achat" type="date" required max={aujourdhuiIso()} {...champ('dateAchat')} />
          <Champ libelle="Fournisseur" maxLength={150} {...champ('fournisseur')} />
          <Champ libelle="Numéro de facture" maxLength={100} {...champ('facture')} />
          <Texte libelle="Observations" {...champ('observations')} />
          {facture.champ}
        </>
      )}
    </FormulaireDialogue>
  )
}

/** Déclaration d'un bon perdu. */
function DialoguePerte({ bon: b, onFermer, onFait }: { bon: BonSitue } & Suite) {
  const [date, setDate] = useState(aujourdhuiIso())
  const [motif, setMotif] = useState('')
  return (
    <FormulaireDialogue
      titre={`Bon n° ${b.numero} perdu`}
      icone="alerte"
      teinte="brique"
      intro={`${htg(b.valeur)}. ${b.lieu} Il ne comptera plus dans ce qui reste.`}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/stock-bons/numeros/${b.id}/perte`, { date, motif })
        onFait()
      }}
    >
      <Champ libelle="Perdu le" type="date" required max={aujourdhuiIso()} valeur={date} onChange={setDate} />
      <Texte libelle="Ce qui s'est passé" requis valeur={motif} onChange={setMotif} />
    </FormulaireDialogue>
  )
}

/** Compare les bons du coffre au stock de SIGA ; les manquants se déclarent perdus ici même. */
function DialogueControle({ onFermer, onFait }: Suite) {
  const [valeur, setValeur] = useState('')
  const [numeros, setNumeros] = useState('')
  const [resultat, setResultat] = useState<ControleBons | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  // Déclare perdus tous les bons absents du coffre au contrôle.
  const declarer = async () => {
    setErreur(null)
    try {
      for (const b of resultat!.manquants) {
        await api.post(`/api/vehicules/stock-bons/numeros/${b.id}/perte`, { motif: `Absent du coffre au contrôle du ${dateFr(aujourdhuiIso())}` })
      }
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <FormulaireDialogue
      titre="Contrôler le coffre"
      icone="carburant"
      teinte="ambre"
      intro="Indiquez les bons que vous avez vraiment en main. SIGA dit lesquels manquent, sans rien changer au stock."
      libelleEnvoi="Comparer"
      onFermer={onFermer}
      envoyer={async () => setResultat(await api.post<ControleBons>('/api/vehicules/stock-bons/controle', { valeur: Number(valeur), numeros }))}
    >
      <Choix
        libelle="Valeur"
        vide="— Choisir —"
        valeur={valeur}
        onChange={(v) => {
          setValeur(v)
          setResultat(null)
        }}
        libelles={VALEURS}
      />
      <Texte
        libelle="Numéros dans le coffre"
        aide="Exemple : 001201 à 001250, 001260. Laissez vide si le coffre n'en contient plus."
        max={5000}
        valeur={numeros}
        onChange={(n) => {
          setNumeros(n)
          setResultat(null)
        }}
      />
      {resultat && (
        <div role="status">
          <p className={`alerte ${resultat.manquants.length > 0 ? 'alerte-erreur' : 'alerte-succes'}`}>
            Bons bien présents : {resultat.presents}. {resultat.manquants.length === 0 ? 'Aucun ne manque.' : `${resultat.manquants.length} ${resultat.manquants.length > 1 ? 'manquent' : 'manque'} : `}
            {resultat.manquants.map((b) => b.numero).join(', ')}
          </p>
          {resultat.inattendus.map((b) => (
            <p key={b.id} className="alerte alerte-info">
              Le n° {b.numero} est dans le coffre, mais SIGA indique : {b.lieu}
            </p>
          ))}
          {resultat.inconnus.length > 0 && <p className="alerte alerte-info">Numéros jamais enregistrés à l'achat : {resultat.inconnus.join(', ')}.</p>}
          {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
          {resultat.manquants.length > 0 && (
            <button type="button" className="secondaire" onClick={declarer}>
              Déclarer {resultat.manquants.length > 1 ? `ces ${resultat.manquants.length} bons perdus` : 'ce bon perdu'}
            </button>
          )}
        </div>
      )}
    </FormulaireDialogue>
  )
}
