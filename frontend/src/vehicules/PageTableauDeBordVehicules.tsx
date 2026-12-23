import { Link } from 'react-router-dom'
import { Barres, Chiffre } from '../composants/TableauDeBord.tsx'
import { useDonnees } from '../composants/outils.ts'
import { dateHeure, htg, moisFr, quand } from './formats.ts'
import { PastilleEtat } from './Pastilles.tsx'
import type { TableauVehicules } from './types.ts'

/** Accueil du module Véhicules : l'état du parc aujourd'hui et ce qui attend une action. */
export default function PageTableauDeBordVehicules() {
  const { donnees: t, erreur } = useDonnees<TableauVehicules>('/api/vehicules/tableau-de-bord')
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!t) return <p className="chargement">Chargement…</p>
  const mois = t.generatrices.at(-1)
  // L'interface est parfois en ligne avant le serveur : ce champ peut manquer.
  const bonsVehicules = t.carburantVehicules ?? []
  return (
    <section>
      <div className="titre-page">
        <h2>Véhicules</h2>
        <nav className="tdb-raccourcis" aria-label="Raccourcis des véhicules">
          <Link to="/vehicules/parc">Parc</Link>
          <Link to="/vehicules/demandes?vue=TOUTES">Demandes</Link>
          <Link to="/vehicules/carburant">Carburant</Link>
          <Link to="/vehicules/echeances">Échéances</Link>
        </nav>
      </div>
      {t.vehicules === 0 && (
        <p className="alerte alerte-info">
          Aucun véhicule n'est encore enregistré. <Link to="/vehicules/parc">Commencez par le parc</Link>.
        </p>
      )}
      <div className="tdb-chiffres">
        <Chiffre valeur={t.disponibles} libelle={`Disponibles aujourd'hui, sur ${t.vehicules} véhicules`} lien="/vehicules/parc" />
        <Chiffre valeur={t.enMission} libelle="En mission" lien="/vehicules/demandes?vue=TOUTES&statut=ATTRIBUEE" />
        <Chiffre valeur={t.affectes} libelle="Affectés à un agent ou un service" lien="/vehicules/parc" />
        <Chiffre valeur={t.enEntretien} libelle="Au garage" lien="/vehicules/parc?statut=EN_ENTRETIEN" />
        <Chiffre valeur={t.horsService} libelle="Hors service" lien="/vehicules/parc?statut=HORS_SERVICE" alerte />
        <Chiffre valeur={t.aValider} libelle="Demandes à valider par vous" lien="/vehicules/demandes?vue=A_VALIDER" alerte />
        <Chiffre valeur={t.aAttribuer} libelle="Véhicules à attribuer" lien="/vehicules/demandes?vue=TOUTES&statut=VALIDEE" alerte />
        <Chiffre valeur={t.echeancesDepassees} libelle="Échéances dépassées" lien="/vehicules/echeances" alerte />
        <Chiffre valeur={t.compteursARelever} libelle="Compteurs non relevés depuis un mois" lien="/vehicules/echeances" alerte />
        <Chiffre valeur={t.fichesDuMois} libelle="Fiches de carburant dotées ce mois-ci" lien="/vehicules/carburant" />
        <Chiffre
          valeur={mois?.gallons ?? 0}
          libelle={`Gallons pour les génératrices ce mois-ci (${htg(mois?.montant ?? 0)})`}
          lien="/vehicules/carburant?onglet=bons"
        />
      </div>
      <div className="tdb-grille">
        <section className="tdb-bloc">
          <h2>Missions en cours et à venir</h2>
          {t.missions.length === 0 ? (
            <p className="discret">Aucune mission prévue.</p>
          ) : (
            <ul className="tdb-liste">
              {t.missions.map((m) => (
                <li key={m.demande.id}>
                  <Link to={`/vehicules/demandes/${m.demande.id}`}>{m.demande.destination}</Link>
                  <span className="discret">
                    {' '}
                    – {m.demande.vehicule}, du {dateHeure(m.demande.depart)} au {dateHeure(m.demande.retour)}
                  </span>
                  {m.enRetard ? (
                    <span className="pastille pastille-brique">Retour en retard</span>
                  ) : m.aReattribuer ? (
                    <span className="pastille pastille-brique">Véhicule indisponible : à remplacer</span>
                  ) : (
                    m.enCours && <span className="pastille pastille-verte">En cours</span>
                  )}
                </li>
              ))}
            </ul>
          )}
        </section>
        <section className="tdb-bloc">
          <h2>Échéances proches ou dépassées</h2>
          {t.echeances.length === 0 ? (
            <p className="discret">Rien à prévoir pour le moment.</p>
          ) : (
            <ul className="tdb-liste">
              {t.echeances.map((e) => (
                <li key={`${e.nature}-${e.objetId}`}>
                  <Link to={`/vehicules/parc/${e.vehiculeId}`}>{e.libelle}</Link>
                  <span className="discret">
                    {' '}
                    – {e.vehicule}, {quand(e)}
                  </span>
                  <PastilleEtat etat={e.etat} />
                </li>
              ))}
            </ul>
          )}
          <p className="tdb-pied">
            <Link to="/vehicules/echeances">Toutes les échéances</Link>
          </p>
        </section>
        <Barres
          titre="Bons des véhicules, en gourdes, 6 derniers mois"
          vide="Aucun bon."
          total={bonsVehicules.reduce((s, m) => s + m.montant, 0)}
          lignes={bonsVehicules.filter((m) => m.montant > 0).map((m) => ({ cle: m.mois, libelle: moisFr(m.mois), nombre: m.montant }))}
        />
        <Barres
          titre="Gallons des génératrices, 6 derniers mois"
          vide="Aucun bon."
          total={t.generatrices.reduce((s, m) => s + m.gallons, 0)}
          lignes={t.generatrices.filter((m) => m.gallons > 0).map((m) => ({ cle: m.mois, libelle: `${moisFr(m.mois)} · ${htg(m.montant)}`, nombre: m.gallons }))}
        />
      </div>
    </section>
  )
}
