import { Link } from 'react-router-dom'
import { Chiffre } from '../composants/TableauDeBord.tsx'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { aFaire, type MesEvaluations } from '../evaluation/types.ts'
import type { BienConfie, Intervention } from '../patrimoine/types.ts'
import type { DemandeResume, DossierVue, Solde } from '../rh/types.ts'

/**
 * « Mon espace » : la partie de l'accueil que voit chaque agent, même sans rôle de gestion
 * (un compte qui vient d'être ouvert n'a souvent aucun rôle). Elle reprend ce qui est ouvert
 * à tous : mes congés et mon solde, mon dossier, les biens qui me sont confiés.
 */
export default function MonEspace() {
  // 204 (compte non relié à un dossier) donne undefined ; null = pas encore chargé.
  const { donnees: dossier, erreur: erreurDossier } = useDonnees<DossierVue | undefined>('/api/rh/mon-dossier')
  const agentId = dossier?.agent.id
  const { donnees: soldes } = useDonnees<Solde[]>(agentId ? `/api/rh/agents/${agentId}/soldes` : null)
  const { donnees: demandes } = useDonnees<DemandeResume[]>('/api/rh/conges?vue=MES_DEMANDES')
  const { donnees: biens } = useDonnees<BienConfie[]>('/api/patrimoine/mes-biens')
  const { donnees: interventions } = useDonnees<Intervention[]>('/api/patrimoine/mes-interventions')

  const { donnees: evaluations } = useDonnees<MesEvaluations>('/api/evaluations/mes-evaluations')
  const evaluationsAFaire = evaluations ? aFaire(evaluations, aujourdhuiIso()).length : 0

  const enCours = demandes?.filter((d) => d.statut === 'EN_COURS') ?? []
  const aVenir = (demandes ?? [])
    .filter((d) => d.statut === 'ACCORDEE' && d.dateFin >= aujourdhui())
    .sort((a, b) => a.dateDebut.localeCompare(b.dateDebut))
  const interventionsOuvertes = interventions?.filter((i) => i.statut === 'OUVERTE' || i.statut === 'EN_COURS') ?? []
  const nonRelie = dossier === undefined && !erreurDossier

  return (
    <section>
      <div className="titre-page">
        <h2>Mon espace</h2>
        <nav className="tdb-raccourcis" aria-label="Raccourcis de mon espace">
          <Link to="/rh/conges?nouvelle=1">Demander un congé</Link>
          <Link to="/rh/mon-dossier">Mon dossier</Link>
          <Link to="/patrimoine/mes-biens">Mes biens</Link>
          <Link to="/organigramme">Organigramme</Link>
        </nav>
      </div>
      {nonRelie && (
        <p className="alerte alerte-info">
          Votre compte n'est relié à aucun dossier du personnel : votre solde de congés ne peut pas être calculé.
          Adressez-vous à la direction des ressources humaines.
        </p>
      )}
      <div className="tdb-chiffres">
        {soldes?.map((s) => (
          <Chiffre
            key={s.typeId}
            valeur={s.restant}
            libelle={`Jours de ${s.type.toLowerCase()} restants (${s.libelleExercice})`}
            lien="/rh/conges"
          />
        ))}
        <Chiffre valeur={enCours.length} libelle="Demandes de congé en cours" lien="/rh/conges" />
        {evaluationsAFaire > 0 && (
          <Chiffre valeur={evaluationsAFaire} libelle="Évaluations à faire" lien="/evaluations" alerte />
        )}
        <Chiffre valeur={biens?.length ?? 0} libelle="Biens qui me sont confiés" lien="/patrimoine/mes-biens" />
        <Chiffre
          valeur={interventionsOuvertes.length}
          libelle="Demandes d'intervention ouvertes"
          lien="/patrimoine/mes-biens"
        />
      </div>
      <div className="tdb-grille">
        <section className="tdb-bloc">
          <h2>Mes demandes de congé en cours</h2>
          {enCours.length === 0 ? (
            <p className="discret">Aucune demande en cours.</p>
          ) : (
            <ul className="tdb-liste">
              {enCours.map((d) => (
                <li key={d.id}>
                  <Link to={`/rh/conges/${d.id}`}>{d.type}</Link>
                  <span className="discret">
                    {' '}
                    – du {dateFr(d.dateDebut)} au {dateFr(d.dateFin)}
                    {d.etapeEnAttente && `, en attente : ${d.etapeEnAttente}`}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </section>
        <section className="tdb-bloc">
          <h2>Mes prochains congés</h2>
          {aVenir.length === 0 ? (
            <p className="discret">Aucun congé accordé à venir.</p>
          ) : (
            <ul className="tdb-liste">
              {aVenir.map((d) => (
                <li key={d.id}>
                  <Link to={`/rh/conges/${d.id}`}>{d.type}</Link>
                  <span className="discret">
                    {' '}
                    – du {dateFr(d.dateDebut)} au {dateFr(d.dateFin)}, reprise le {dateFr(d.dateReprise)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </section>
  )
}

function aujourdhui(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}
