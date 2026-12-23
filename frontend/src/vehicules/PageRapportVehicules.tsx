import type { ReactNode } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { Champ } from './Champs.tsx'
import { NoteCouts, TableauCouts } from './Couts.tsx'
import { gallons, htg, km, kmParGallon, moisFr } from './formats.ts'
import type { Conso, EtatService, PapierVehicule, RapportParc } from './types.ts'

const ETATS: Record<EtatService, { libelle: string; teinte: string }> = {
  AU_GARAGE: { libelle: 'Au garage', teinte: 'pastille-bleue' },
  SIGNALE: { libelle: 'Signalé', teinte: 'pastille-brique' },
  DEPASSE: { libelle: 'Dépassé', teinte: 'pastille-brique' },
  PROCHE: { libelle: 'Proche', teinte: 'pastille-ambre' },
  JAMAIS_FIXE: { libelle: 'À fixer', teinte: 'pastille-ambre' },
}

/** Premier et dernier jour du mois précédent. */
function moisDernier(jour: string): [string, string] {
  const [a, m] = jour.split('-').map(Number)
  const iso = (d: Date) => d.toISOString().slice(0, 10)
  return [iso(new Date(Date.UTC(a, m - 2, 1))), iso(new Date(Date.UTC(a, m - 1, 0)))]
}

/** Rapport du parc sur une période : véhicules, bons et carburant, en gallons et en gourdes. */
export default function PageRapportVehicules() {
  const [params, setParams] = useSearchParams()
  const jour = aujourdhuiIso()
  const du = params.get('du') ?? `${jour.slice(0, 7)}-01`
  const au = params.get('au') ?? jour
  const choisir = (debut: string, fin: string) => setParams({ du: debut, au: fin }, { replace: true })
  const periode = `du=${du}&au=${au}`
  const { donnees: r, erreur } = useDonnees<RapportParc>(du && au ? `/api/vehicules/rapport?${periode}` : null)
  return (
    <section>
      <div className="titre-page">
        <h1>Rapport des véhicules et du carburant</h1>
        <div className="barre-actions">
          <button className="secondaire" onClick={() => window.print()}>
            Imprimer
          </button>
          <a className="bouton" href={`/api/vehicules/rapport/excel?${periode}`} download>
            Télécharger en Excel
          </a>
        </div>
      </div>
      <div className="filtres masque-impression">
        <Champ libelle="Du" type="date" max={au} valeur={du} onChange={(x) => choisir(x, au)} />
        <Champ libelle="Au" type="date" min={du} valeur={au} onChange={(x) => choisir(du, x)} />
        <button className="lien" onClick={() => choisir(`${jour.slice(0, 7)}-01`, jour)}>
          Ce mois-ci
        </button>
        <button className="lien" onClick={() => choisir(...moisDernier(jour))}>
          Le mois dernier
        </button>
        <button className="lien" onClick={() => choisir(`${jour.slice(0, 4)}-01-01`, jour)}>
          Cette année
        </button>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {!r && !erreur && <p className="chargement">Chargement…</p>}
      {r && <Contenu rapport={r} />}
    </section>
  )
}

function Contenu({ rapport: r }: { rapport: RapportParc }) {
  const anormales = r.parVehicule.filter((v) => v.consommation?.anormale)
  const aFaire = new Set(r.services.map((s) => s.vehiculeId)).size
  const couts = r.parVehicule.flatMap((v) => (v.cout && v.cout.total > 0 ? [{ ...v, cout: v.cout }] : []))
  return (
    <>
      <p>
        Période du {dateFr(r.du)} au {dateFr(r.au)}. Les bons annulés ne comptent pas.
      </p>
      <div className="tdb-chiffres">
        <Tuile valeur={gallons(r.total.gallons)} libelle="Carburant au total" />
        <Tuile valeur={htg(r.total.montant)} libelle={`Montant de ${r.total.bons} bons`} />
        <Tuile valeur={gallons(r.vehicules.gallons)} libelle={`Véhicules, pour ${htg(r.vehicules.montant)}`} />
        <Tuile valeur={gallons(r.generatrices.gallons)} libelle={`Génératrices, pour ${htg(r.generatrices.montant)}`} />
        <Tuile valeur={String(aFaire)} libelle="Véhicules qui demandent un service" alerte={aFaire > 0} />
      </div>
      {r.total.sansGallons > 0 && (
        <p className="alerte alerte-info">
          {r.total.sansGallons > 1 ? `${r.total.sansGallons} bons n'ont pas encore leurs` : "1 bon n'a pas encore ses"} gallons : le total en gallons est
          donc incomplet. <Link to="/vehicules/carburant?onglet=vehicules">Saisir les retours</Link>
        </p>
      )}

      <Bloc titre="Véhicules qui demandent un service" colonnes={['Véhicule', 'Service', 'Prévu', '#Compteur', 'État']} vide="Aucun service à faire.">
        {r.services.map((s, i) => (
          <tr key={i}>
            <td>
              <Link to={`/vehicules/parc/${s.vehiculeId}`}>{s.vehicule}</Link>
            </td>
            <td>{s.besoin}</td>
            <td>
              {s.etat === 'AU_GARAGE' ? `Entré le ${dateFr(s.date)}` : s.etat === 'SIGNALE' ? `Signalé le ${dateFr(s.date)}` : [dateFr(s.date), s.kilometrage != null && `à ${km(s.kilometrage)}`].filter(Boolean).join(' ou ')}
            </td>
            <td className="nombre">{km(s.kilometrageActuel)}</td>
            <td>
              <span className={`pastille ${ETATS[s.etat].teinte}`}>{ETATS[s.etat].libelle}</span>
            </td>
          </tr>
        ))}
      </Bloc>
      <p className="aide">Situation d'aujourd'hui, d'après le dernier kilométrage saisi.</p>

      {r.papiers && (
        <Bloc titre="Papiers des véhicules" colonnes={['Véhicule', 'Assurance auto', 'Vignette', "Plaque d'immatriculation", 'Vitres teintées']} vide="Aucun véhicule.">
          {r.papiers.map((p) => (
            <tr key={p.vehiculeId}>
              <td>
                <Link to={`/vehicules/parc/${p.vehiculeId}`}>{p.vehicule}</Link>
              </td>
              <CellulePapier papier={p.assurance} />
              <CellulePapier papier={p.vignette} />
              <CellulePapier papier={p.plaque} />
              <CellulePapier papier={p.vitresTeintees} facultatif />
            </tr>
          ))}
        </Bloc>
      )}

      <Bloc
        titre="Par véhicule"
        colonnes={['Véhicule', '#Missions', '#Distance', '#Bons', '#Gallons', '#Montant', '#Consommation', '#Entretien et pièces']}
        vide="Aucun véhicule."
      >
        {r.parVehicule.map((v) => (
          <tr key={v.id}>
            <td>
              <Link to={`/vehicules/parc/${v.id}`}>{v.libelle}</Link>
              {v.affectation && <div className="discret">{v.affectation}</div>}
            </td>
            <td className="nombre">{v.missions}</td>
            <td className="nombre">{km(v.kilometres)}</td>
            <Cellules conso={v.carburant} />
            <td className="nombre">
              {kmParGallon(v.kmParGallon)}
              {v.consommation?.anormale && (
                <div>
                  <span className="pastille pastille-brique">Anormale</span>
                </div>
              )}
            </td>
            <td className="nombre">{htg(v.entretien)}</td>
          </tr>
        ))}
      </Bloc>

      {couts.length > 0 && (
        <>
          <h2>Coût total par véhicule</h2>
          <TableauCouts
            titre="Véhicule"
            derniere="Par kilomètre"
            lignes={couts.map((v) => ({
              cle: v.id,
              libelle: <Link to={`/vehicules/parc/${v.id}`}>{v.libelle}</Link>,
              cout: v.cout,
              fin: v.kilometres > 0 ? htg(Math.round(v.cout.total / v.kilometres)) : '',
            }))}
          />
          <NoteCouts />
        </>
      )}

      {anormales.length > 0 && (
        <Bloc titre="Consommation anormale" colonnes={['Véhicule', '#Habitude', '#Trois derniers pleins', '#Écart']} vide="">
          {anormales.map((v) => (
            <tr key={v.id}>
              <td>
                <Link to={`/vehicules/parc/${v.id}`}>{v.libelle}</Link>
              </td>
              <td className="nombre">{kmParGallon(v.consommation?.habituelle)}</td>
              <td className="nombre">{kmParGallon(v.consommation?.recente)}</td>
              <td className="nombre">{v.consommation?.ecart} %</td>
            </tr>
          ))}
        </Bloc>
      )}

      <Bloc
        titre="Pièces usagées changées"
        colonnes={['Date', 'Véhicule', 'Pièce', '#Quantité', '#Compteur', 'Fournisseur', '#Coût']}
        vide="Aucune pièce changée sur cette période."
      >
        {r.pieces.map((p, i) => (
          <tr key={i}>
            <td>{dateFr(p.date)}</td>
            <td>
              <Link to={`/vehicules/parc/${p.vehiculeId}`}>{p.vehicule}</Link>
            </td>
            <td>
              {p.piece}
              {p.reference && <div className="discret">{p.reference}</div>}
            </td>
            <td className="nombre">{p.quantite}</td>
            <td className="nombre">{km(p.kilometrage)}</td>
            <td>{p.duStock ? "Stock de l'ARCA" : p.fournisseur}</td>
            <td className="nombre">{htg(p.cout)}</td>
          </tr>
        ))}
      </Bloc>

      <Bloc
        titre="Bons par direction et service"
        colonnes={['Direction ou service', '#Montant reçu', '#Bons donnés', '#Gallons', '#Montant donné', "#Reste aujourd'hui"]}
        vide="Aucun bon sur cette période."
      >
        {r.parEntite.map((e) => (
          <tr key={e.directionId ?? 'logistique'}>
            <td>{e.libelle}</td>
            <td className="nombre">{e.directionId != null && htg(e.montantRecu)}</td>
            <Cellules conso={e.donnes} />
            <td className="nombre">{htg(e.reste)}</td>
          </tr>
        ))}
      </Bloc>

      {r.personnes.length > 0 && (
        <Bloc titre="Bons remis à des personnes" colonnes={['Nom', '#Bons', '#Montant']} vide="">
          {r.personnes.map((p) => (
            <tr key={p.nom}>
              <td>{p.nom}</td>
              <td className="nombre">{p.bonsRecus}</td>
              <td className="nombre">{htg(p.montantRecu)}</td>
            </tr>
          ))}
        </Bloc>
      )}

      <Bloc titre="Par génératrice" colonnes={['Génératrice', '#Bons', '#Gallons', '#Montant']} vide="Aucun bon sur cette période.">
        {r.parGeneratrice.map((g) => (
          <tr key={g.id}>
            <td>{g.libelle}</td>
            <Cellules conso={g.carburant} />
          </tr>
        ))}
      </Bloc>

      <Bloc
        titre="Par mois"
        colonnes={['Mois', '#Gallons véhicules', '#Montant véhicules', '#Gallons génératrices', '#Montant génératrices', '#Montant total']}
        vide=""
      >
        {r.parMois.map((m) => (
          <tr key={m.mois}>
            <td>{moisFr(m.mois)}</td>
            <td className="nombre">{gallons(m.vehicules.gallons)}</td>
            <td className="nombre">{htg(m.vehicules.montant)}</td>
            <td className="nombre">{gallons(m.generatrices.gallons)}</td>
            <td className="nombre">{htg(m.generatrices.montant)}</td>
            <td className="nombre">{htg(m.total.montant)}</td>
          </tr>
        ))}
      </Bloc>
    </>
  )
}

function Tuile({ valeur, libelle, alerte = false }: { valeur: string; libelle: string; alerte?: boolean }) {
  return (
    <div className={`tdb-chiffre${alerte ? ' tdb-chiffre-alerte' : ''}`}>
      <span className="tdb-valeur">{valeur}</span>
      <span className="tdb-libelle">{libelle}</span>
    </div>
  )
}

/** Date d'expiration d'un papier, et ce qu'il faut faire. */
function CellulePapier({ papier: p, facultatif = false }: { papier: PapierVehicule | null; facultatif?: boolean }) {
  if (!p) {
    return <td>{!facultatif && <span className="pastille pastille-brique">Non enregistrée</span>}</td>
  }
  return (
    <td>
      {dateFr(p.expiration)}
      {p.etat !== 'A_VENIR' && (
        <div>
          <span className={`pastille ${p.etat === 'PROCHE' ? 'pastille-ambre' : 'pastille-brique'}`}>{p.etat === 'PROCHE' ? 'Proche' : 'Expirée'}</span>
        </div>
      )}
    </td>
  )
}

function Cellules({ conso: c }: { conso: Conso }) {
  return (
    <>
      <td className="nombre">{c.bons}</td>
      <td className="nombre">
        {/* Zéro serait faux quand aucun bon ne porte ses gallons. */}
        {(c.sansGallons === 0 || c.gallons > 0) && gallons(c.gallons)}
        {c.sansGallons > 0 && <div className="discret">{c.sansGallons} sans gallons</div>}
      </td>
      <td className="nombre">{htg(c.montant)}</td>
    </>
  )
}

/** Une colonne dont le titre commence par « # » contient des nombres. */
function Bloc({ titre, colonnes, vide, children }: { titre: string; colonnes: string[]; vide: string; children: ReactNode[] }) {
  return (
    <>
      <h2>{titre}</h2>
      {children.length === 0 ? (
        <p className="discret">{vide}</p>
      ) : (
        <table className="tableau tableau-rapport">
          <thead>
            <tr>
              {colonnes.map((c) => (
                <th key={c} className={c.startsWith('#') ? 'nombre' : undefined}>
                  {c.replace('#', '')}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>{children}</tbody>
        </table>
      )}
    </>
  )
}
