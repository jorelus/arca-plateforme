import type { ReactNode } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import { Champ } from './Champs.tsx'
import { NoteCouts, TableauCouts } from './Couts.tsx'
import { gallons, htg, km, kmParGallon, moisFr } from './formats.ts'
import { PastilleReparation } from './Pastilles.tsx'
import { LIBELLES_CARBURANT, LIBELLES_TYPE, type Conso, type EtatService, type LigneVehicule, type PapierVehicule, type RapportParc } from './types.ts'

/** Libellé et couleur de l'état d'un entretien. */
const ETATS: Record<EtatService, { libelle: string; teinte: string }> = {
  AU_GARAGE: { libelle: 'Au garage', teinte: 'pastille-bleue' },
  SIGNALE: { libelle: 'Signalé', teinte: 'pastille-brique' },
  DEPASSE: { libelle: 'Dépassé', teinte: 'pastille-brique' },
  PROCHE: { libelle: 'Proche', teinte: 'pastille-ambre' },
  JAMAIS_FIXE: { libelle: 'À fixer', teinte: 'pastille-ambre' },
}

const FILTRES = ['direction', 'type', 'vehicule', 'chauffeur', 'carburant'] as const

/** Filtres du rapport, gardés dans l'adresse : l'impression, les PDF et le fichier Excel les suivent. */
function Filtres({ params, changer }: { params: URLSearchParams; changer: (valeurs: Record<string, string>) => void }) {
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/organigramme')
  const { donnees: vehicules } = useDonnees<LigneVehicule[]>('/api/vehicules/parc')
  const { donnees: chauffeurs } = useDonnees<{ id: number; nom: string }[]>('/api/vehicules/rapport/chauffeurs')
  const type = params.get('type') ?? ''
  // Liste déroulante d'un filtre, tenu dans l'adresse de la page.
  const liste = (cle: (typeof FILTRES)[number], libelle: string, vide: string, options: [string | number, string][]) => (
    <label>
      {libelle}
      <select value={params.get(cle) ?? ''} onChange={(e) => changer({ [cle]: e.target.value })}>
        <option value="">{vide}</option>
        {options.map(([valeur, texte]) => (
          <option key={valeur} value={valeur}>
            {texte}
          </option>
        ))}
      </select>
    </label>
  )
  return (
    <div className="filtres masque-impression">
      <ChoixEntite
        entites={entites?.filter((e) => e.type !== 'CONSEIL_ADMINISTRATION') ?? []}
        valeur={Number(params.get('direction')) || null}
        onChange={(id) => changer({ direction: id ? String(id) : '' })}
        libelle="Direction ou service"
        videAutorise
        libelleVide="Toutes"
      />
      <label>
        Type de véhicule
        <select value={type} onChange={(e) => changer({ type: e.target.value, vehicule: '' })}>
          <option value="">Tous</option>
          {Object.entries(LIBELLES_TYPE).map(([valeur, texte]) => (
            <option key={valeur} value={valeur}>
              {texte}
            </option>
          ))}
        </select>
      </label>
      {liste('vehicule', 'Véhicule', 'Tous', (vehicules ?? []).filter((v) => !type || v.type === type).map((v) => [v.id, v.libelle]))}
      {liste('chauffeur', 'Chauffeur', 'Tous', (chauffeurs ?? []).map((c) => [c.id, c.nom]))}
      {liste('carburant', 'Carburant', 'Tous', Object.entries(LIBELLES_CARBURANT))}
    </div>
  )
}

/** Premier et dernier jour du mois précédent. */
function moisDernier(jour: string): [string, string] {
  const [a, m] = jour.split('-').map(Number)
  // Date au format de l'adresse (AAAA-MM-JJ).
  const iso = (d: Date) => d.toISOString().slice(0, 10)
  return [iso(new Date(Date.UTC(a, m - 2, 1))), iso(new Date(Date.UTC(a, m - 1, 0)))]
}

/** Rapport du parc sur une période : véhicules, bons et carburant, en gallons et en gourdes. */
export default function PageRapportVehicules() {
  const [params, setParams] = useSearchParams()
  const jour = aujourdhuiIso()
  const du = params.get('du') ?? `${jour.slice(0, 7)}-01`
  const au = params.get('au') ?? jour
  // Change des filtres dans l'adresse ; une valeur vide retire le filtre.
  const changer = (valeurs: Record<string, string>) =>
    setParams(
      (p) => {
        Object.entries(valeurs).forEach(([cle, v]) => (v ? p.set(cle, v) : p.delete(cle)))
        return p
      },
      { replace: true },
    )
  // Choisit une période toute faite.
  const choisir = (debut: string, fin: string) => changer({ du: debut, au: fin })
  const actifs = FILTRES.filter((cle) => params.get(cle))
  const periode = [`du=${du}`, `au=${au}`, ...actifs.map((cle) => `${cle}=${encodeURIComponent(params.get(cle) ?? '')}`)].join('&')
  const { donnees: r, erreur } = useDonnees<RapportParc>(du && au ? `/api/vehicules/rapport?${periode}` : null)
  return (
    <section>
      <div className="titre-page">
        <h1>Rapport des véhicules et du carburant</h1>
        <div className="barre-actions">
          <button className="secondaire" onClick={() => window.print()}>
            Imprimer
          </button>
          <a className="bouton" href={`/api/vehicules/rapport/vehicules/pdf?${periode}`} download>
            PDF des véhicules
          </a>
          <a className="bouton" href={`/api/vehicules/rapport/carburant/pdf?${periode}`} download>
            PDF du carburant
          </a>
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
      <Filtres params={params} changer={changer} />
      {actifs.length > 0 && (
        <p className="masque-impression">
          <button className="lien" onClick={() => changer(Object.fromEntries(FILTRES.map((cle) => [cle, ''])))}>
            Retirer les filtres
          </button>
        </p>
      )}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {!r && !erreur && <p className="chargement">Chargement…</p>}
      {r && <Contenu rapport={r} lien={(directionId) => `/vehicules/rapport?du=${du}&au=${au}&direction=${directionId}`} />}
    </section>
  )
}

/** Tableaux du rapport. */
function Contenu({ rapport: r, lien }: { rapport: RapportParc; lien: (directionId: number) => string }) {
  const anormales = r.parVehicule.filter((v) => v.consommation?.anormale)
  const aFaire = new Set(r.services.map((s) => s.vehiculeId)).size
  const couts = r.parVehicule.flatMap((v) => (v.cout && v.cout.total > 0 ? [{ ...v, cout: v.cout }] : []))
  // Vrai si ce filtre est appliqué.
  const filtre = (nom: string) => r.filtres?.some((f) => f.nom === nom)
  // Une direction ou un chauffeur n'a pas de génératrice.
  const generatrices = !r.filtres?.length || r.generatrices.bons > 0
  return (
    <>
      <p>
        Période du {dateFr(r.du)} au {dateFr(r.au)}. Les bons annulés ne comptent pas.
      </p>
      {r.filtres && r.filtres.length > 0 && (
        <p className="filtres">
          {r.filtres.map((f) => (
            <span key={f.nom} className="pastille pastille-bleue">
              {f.nom} : {f.valeur}
            </span>
          ))}
        </p>
      )}
      {filtre('Chauffeur') && (
        <p className="aide">
          Ce rapport compte les véhicules confiés au chauffeur, les missions qu'il a conduites et les bons retirés à son nom.
        </p>
      )}
      <div className="tdb-chiffres">
        <Tuile valeur={gallons(r.total.gallons)} libelle="Carburant au total" />
        <Tuile valeur={htg(r.total.montant)} libelle={`Montant de ${r.total.bons} bons et pleins`} />
        <Tuile valeur={gallons(r.vehicules.gallons)} libelle={`Véhicules, pour ${htg(r.vehicules.montant)}`} />
        {generatrices && <Tuile valeur={gallons(r.generatrices.gallons)} libelle={`Génératrices, pour ${htg(r.generatrices.montant)}`} />}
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

      {!filtre('Direction ou service') && r.parDirection && r.parDirection.length > 0 && (
        <>
          <Bloc
            titre="Par direction"
            colonnes={['Direction', '#Véhicules', '#Missions', '#Bons', '#Gallons', '#Montant', '#Entretien et pièces', '#Coût total']}
            vide=""
          >
            {r.parDirection.map((d) => (
              <tr key={d.directionId ?? 'aucune'}>
                <td>{d.directionId != null ? <Link to={lien(d.directionId)}>{d.libelle}</Link> : d.libelle}</td>
                <td className="nombre">{d.vehicules}</td>
                <td className="nombre">{d.missions}</td>
                <Cellules conso={d.carburant} />
                <td className="nombre">{htg(d.cout.entretien + d.cout.pieces)}</td>
                <td className="nombre">{htg(d.cout.total)}</td>
              </tr>
            ))}
          </Bloc>
          <p className="aide">Chaque direction compte ses services. Cliquez sur son nom pour ouvrir son rapport.</p>
        </>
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

      {r.reparations && (
        <Bloc
          titre="Demandes de réparation"
          colonnes={['Demandée le', 'Véhicule', 'Problème', 'Garage', '#Devis', '#Coût réel', 'État']}
          vide="Aucune demande de réparation sur cette période."
        >
          {r.reparations.map((d) => (
            <tr key={d.id}>
              <td>
                {dateFr(d.date)}
                <div className="discret">{d.demandeur}</div>
              </td>
              <td>
                <Link to={`/vehicules/reparations/${d.id}`}>{d.vehicule}</Link>
              </td>
              <td>{d.probleme}</td>
              <td>{d.garage}</td>
              <td className="nombre">{htg(d.devis)}</td>
              <td className="nombre">{htg(d.cout)}</td>
              <td>
                <PastilleReparation statut={d.statut} />
              </td>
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
        titre="Bons par direction et service, et pleins payés"
        colonnes={['Direction ou service', '#Montant reçu', '#Bons donnés', '#Gallons', '#Montant donné', "#Reste aujourd'hui"]}
        vide="Aucun bon sur cette période."
      >
        {r.parEntite.map((e) => (
          <tr key={e.directionId ?? e.libelle}>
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

      {generatrices && (
        <Bloc titre="Par génératrice" colonnes={['Génératrice', '#Bons', '#Gallons', '#Montant']} vide="Aucun bon sur cette période.">
          {r.parGeneratrice.map((g) => (
            <tr key={g.id}>
              <td>{g.libelle}</td>
              <Cellules conso={g.carburant} />
            </tr>
          ))}
        </Bloc>
      )}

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

/** Chiffre clé du rapport. */
function Tuile({ valeur, libelle, alerte = false }: { valeur: string; libelle: string; alerte?: boolean }) {
  return (
    <div className={`tdb-chiffre${alerte ? ' tdb-chiffre-alerte' : ''}`}>
      {/* L'unité peut passer à la ligne : un grand montant ne sort plus de sa case. */}
      <span className="tdb-valeur">{valeur.replace('\u00a0', ' ')}</span>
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

/** Cellules de consommation : bons, gallons et montant. */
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
