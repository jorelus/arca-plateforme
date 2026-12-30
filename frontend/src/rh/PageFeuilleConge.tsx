import type { ReactNode } from 'react'
import { Link, useParams } from 'react-router-dom'
import { dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import ExtraitDecret from './ExtraitDecret.tsx'
import { texteChevauchement } from './chevauchement.ts'
import { LIBELLES_STATUT_EMPLOI, informationDuDg, type FeuilleConge } from './types.ts'

type LigneHistorique = FeuilleConge['detail']['historique'][number]

/** Case à cocher imprimée : cochée quand l'avis a été rendu dans SIGA. */
function Case({ cochee, children }: { cochee: boolean; children: ReactNode }) {
  return (
    <span className="feuille-case">
      <span className="feuille-carre" aria-hidden="true">
        {cochee ? '✕' : ''}
      </span>
      {children}
      {cochee && <span className="visuellement-cache"> (coché)</span>}
    </span>
  )
}

/** Trace du circuit pour une étape : son avis, ou la raison pour laquelle elle a été passée. */
function Trace({ h }: { h: LigneHistorique | undefined }) {
  if (!h) return null
  if (h.nature === 'ETAPE_PASSEE') {
    return <p className="feuille-trace">Sans objet : {h.commentaire}</p>
  }
  // Signé : le nom et la date figurent dans la ligne de signature ; reste le commentaire.
  if (h.signataire) {
    return h.commentaire ? <p className="feuille-trace">« {h.commentaire} »</p> : null
  }
  return (
    <p className="feuille-trace">
      Rendu dans SIGA par {h.auteur}, le {dateHeureFr(h.date)}
      {h.commentaire && <> : « {h.commentaire} »</>}
    </p>
  )
}

/** Signature électronique (Orelus, 21 déc. 2026), ou ligne vide tant que l'étape n'est pas signée. */
function Signature({
  h,
  libelle = 'Signature',
  signeeLe,
}: {
  h: LigneHistorique | undefined
  libelle?: string
  /** Date écrite sur le document, pour une décision signée sur papier. */
  signeeLe?: string
}) {
  if (h?.nature === 'ETAPE_PASSEE') return null
  if (h?.codeVerification) {
    return (
      <p className="feuille-signature feuille-signee">
        Signé électroniquement par <strong>{h.signataire ?? h.auteur}</strong>, le {dateHeureFr(h.date)}. Code de
        vérification : <strong className="code-verification">{h.codeVerification}</strong>
      </p>
    )
  }
  if (h?.signataire) {
    return (
      <p className="feuille-signature feuille-signee">
        Signé sur papier par <strong>{h.signataire}</strong>
        {signeeLe && <>, le {dateFr(signeeLe)}</>}. Enregistré dans SIGA par {h.auteur}, le {dateHeureFr(h.date)}.
      </p>
    )
  }
  return <p className="feuille-signature">{libelle} : </p>
}

/**
 * Feuille de congé imprimable, sur le modèle du formulaire papier de la DRH (« Demande d'autorisation
 * de congé annuel ») : identité, état de carrière, période, avis du chef de service et du directeur,
 * contrôle de la DRH, décision de la DG, puis les articles du décret de 2005 sur les congés.
 */
export default function PageFeuilleConge() {
  const { id } = useParams()
  const { donnees: f, erreur } = useDonnees<FeuilleConge>(`/api/rh/conges/${id}/feuille`)
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!f) return <p className="chargement">Chargement…</p>

  const d = f.detail
  const r = d.demande
  const solde = d.solde
  // Dernière action enregistrée pour une étape : une étape reprise ne montre que la plus récente.
  const derniere = (code: string) => [...d.historique].reverse().find((h) => h.etapeCode === code)
  const avis = informationDuDg(d) ? [] : f.etapes.filter((e) => e.nature === 'AVIS')
  const controle = f.etapes.find((e) => e.nature === 'CONTROLE')
  const decision = f.etapes.find((e) => e.nature === 'DECISION')
  const hControle = controle && derniere(controle.code)
  const hDecision = decision && derniere(decision.code)
  const accorde = r.statut === 'ACCORDEE'
  // Le DG informe de son congé : ni avis, ni accord à imprimer.
  const information = informationDuDg(d)
  const refuse = r.statut === 'REFUSEE'
  // Jours restants après ce congé : tant qu'elle est en cours, la demande n'est pas encore déduite
  // du solde (seuls les congés accordés le sont), on la retire donc ici.
  const restant = solde && (r.statut === 'EN_COURS' ? solde.restant - r.joursOuvrables : solde.restant)
  const typeMinuscule = r.type.charAt(0).toLowerCase() + r.type.slice(1)
  // « Autorisation d'absence » : pas de « demande d'autorisation de autorisation… ».
  const titre = informationDuDg(d) ? (/^autorisation/i.test(r.type) ? "Avis d'absence" : `Avis de ${typeMinuscule}`) : /^autorisation/i.test(r.type) ? `Demande d'${typeMinuscule}` : `Demande d'autorisation de ${typeMinuscule}`

  return (
    <section>
      <div className="titre-page feuille-barre">
        <h1>Feuille de congé</h1>
        <div className="barre-actions">
          <Link to={`/rh/conges/${r.id}`}>← Demande n° {r.id}</Link>
          <button onClick={() => window.print()}>Imprimer</button>
        </div>
      </div>

      <article className="feuille-conge" aria-label={`Feuille de congé n° ${r.id}`}>
        <header className="feuille-entete">
          <img src="/logo/arca-simplifie.svg" alt="" width="56" height="56" />
          <div>
            <strong>Autorité de Régulation et de Contrôle des Assurances</strong>
            <span>Direction des ressources humaines</span>
          </div>
          <span className="feuille-numero">N° {r.id}</span>
        </header>
        <h2 className="feuille-titre">
          {titre}
        </h2>

        <dl className="feuille-champs">
          <dt>Date</dt>
          <dd>{dateFr(r.soumiseLe)}</dd>
          <dt>Nom / Prénom</dt>
          <dd>
            {r.agent} <span className="discret">(matricule {r.matricule})</span>
          </dd>
          <dt>Fonction</dt>
          <dd>{r.poste ?? '—'}</dd>
          <dt>Direction / Service / Cellule</dt>
          <dd>{r.direction}</dd>
        </dl>

        <div className="feuille-bloc">
          <p className="feuille-intitule">État de carrière au service de l'État :</p>
          <ul className="feuille-carriere">
            {f.carriere.length === 0 && f.dateEntree && (
              <li>
                {LIBELLES_STATUT_EMPLOI[f.statutEmploi]} depuis le {dateFr(f.dateEntree)}
              </li>
            )}
            {f.carriere.map((p, i) => (
              <li key={i}>
                {LIBELLES_STATUT_EMPLOI[p.statutEmploi]} de {dateFr(p.debut)} à {p.fin ? dateFr(p.fin) : 'ce jour'}
              </li>
            ))}
          </ul>
          <p>
            Total : <strong>{f.anciennete.annees}</strong> année
            {f.anciennete.annees > 1 ? 's' : ''} et <strong>{f.anciennete.mois}</strong> mois
          </p>
        </div>

        <div className="feuille-bloc">
          <p>
            Conformément aux articles 107 à 110 du Décret portant révision du statut général de la Fonction publique
            (2005), je, soussigné(e), {information
              ? /^autorisation/i.test(r.type) ? 'informe de mon absence' : `informe de mon ${typeMinuscule}`
              : `sollicite ${/^autorisation/i.test(r.type) ? 'une' : 'un'} ${typeMinuscule}`} :
          </p>
          <p>
            Du <strong>{dateFr(r.dateDebut)}</strong> au <strong>{dateFr(r.dateFin)}</strong>, exercice{' '}
            <strong>{r.exercice}</strong>, reprise le <strong>{dateFr(r.dateReprise)}</strong>.
          </p>
          {r.chevauchement && <p className="feuille-mention">{texteChevauchement(r.chevauchement)}</p>}
          <p className="feuille-deux">
            <span>
              Soit au total (<strong>{r.joursOuvrables}</strong>) jours ouvrables
            </span>
            {solde && (
              <span>
                Nombre de jours restants : <strong>{restant}</strong>
              </span>
            )}
          </p>
          {d.motif && <p>Motif : {d.motif}</p>}
          <Signature h={d.historique.find((h) => h.nature === 'SOUMISSION')} libelle="Signature de l'agent" />
        </div>

        {avis.map((e) => {
          const h = derniere(e.code)
          return (
            <div key={e.code} className="feuille-bloc">
              <p className="feuille-intitule">{e.libelle}</p>
              <p>
                <Case cochee={h?.avis === 'FAVORABLE'}>Favorable</Case>
                <Case cochee={h?.avis === 'DEFAVORABLE'}>Défavorable dans l'intérêt du service</Case>
              </p>
              <Trace h={h} />
              <Signature h={h} />
            </div>
          )
        })}

        {!information && <div className="feuille-bloc">
          <p className="feuille-intitule">Contrôle et approbation :</p>
          <p className="feuille-deux">
            <span>
              Nombre de jours autorisés : <strong>{hControle?.avis === 'FAVORABLE' ? r.joursOuvrables : '……'}</strong>
            </span>
            <span>
              Nombre de jours restants :{' '}
              <strong>{solde ? `${restant} (exercice ${solde.libelleExercice})` : '……'}</strong>
            </span>
          </p>
          {d.derogation && <p>Dérogation au solde : {d.derogation}</p>}
          <p>
            <Case cochee={accorde}>Congé accordé</Case>
            <Case cochee={refuse}>Congé refusé</Case>
            {refuse && <> Motif du refus : {(hDecision ?? hControle)?.commentaire}</>}
          </p>
          <div className="feuille-deux feuille-visas">
            <div>
              <p>{controle?.libelle ?? 'Direction des ressources humaines'}</p>
              <Trace h={hControle} />
              <Signature h={hControle} />
            </div>
            <div>
              <p>{decision?.libelle ?? 'Direction générale'}</p>
              {d.decisionTitre === 'DGA' && <p>Pour le Directeur général, par délégation de signature</p>}
              {d.decisionTitre === 'INTERIM' && <p>Pour le Directeur général, par intérim</p>}
              <Trace h={hDecision} />
              <Signature h={hDecision} signeeLe={d.papier?.signeeLe} />
            </div>
          </div>
        </div>}

        <section className="feuille-decret">
          <h2>Extraits du décret sur les congés</h2>
          <ExtraitDecret codeType={f.codeType} />
        </section>
      </article>
    </section>
  )
}
