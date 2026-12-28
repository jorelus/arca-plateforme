import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { NoteRequis, Requis, Section } from '../composants/Formulaire.tsx'
import Icone from '../composants/Icone.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import type { PermissionVue, RoleVue } from './types.ts'

/** Rôles et permissions (annexe A.4). */
export default function PageRoles() {
  const { aPermission } = useAuth()
  const peutGerer = aPermission('SOCLE_ROLE_GERER')
  const { donnees: roles, erreur, recharger } = useDonnees<RoleVue[]>('/api/roles')
  const { donnees: permissions } = useDonnees<PermissionVue[]>('/api/permissions')
  const [edition, setEdition] = useState<RoleVue | 'nouveau' | null>(null)

  return (
    <section>
      <div className="titre-page">
        <h1>Rôles</h1>
        {peutGerer && <button onClick={() => setEdition('nouveau')}>Nouveau rôle</button>}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      <table className="tableau">
        <thead>
          <tr>
            <th>Rôle</th>
            <th>Module</th>
            <th>Permissions</th>
            <th>État</th>
            {peutGerer && <th />}
          </tr>
        </thead>
        <tbody>
          {roles?.map((r) => (
            <tr key={r.id} className={r.actif ? '' : 'retiree'}>
              <td>
                <strong>{r.libelle}</strong>
                <div className="discret">
                  {r.code}
                  {r.systeme && ' · livré avec la plateforme'}
                  {r.exige2fa && ' · code à 6 chiffres exigé'}
                </div>
              </td>
              <td>{r.module}</td>
              <td>
                {r.permissions.length === 0 && <span className="discret">Aucune</span>}
                {r.permissions.map((p) => (
                  <div key={p.id}>{p.libelle}</div>
                ))}
              </td>
              <td>{r.actif ? 'Actif' : 'Désactivé'}</td>
              {peutGerer && (
                <td>
                  <button className="lien" onClick={() => setEdition(r)}>
                    Modifier
                  </button>
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
      {edition && permissions && (
        <EditionRole
          role={edition === 'nouveau' ? null : edition}
          permissions={permissions}
          onFermer={() => setEdition(null)}
          onEnregistre={() => {
            setEdition(null)
            recharger()
          }}
        />
      )}
    </section>
  )
}

/** Création ou modification d'un rôle et de ses permissions. */
function EditionRole({
  role,
  permissions,
  onFermer,
  onEnregistre,
}: {
  role: RoleVue | null
  permissions: PermissionVue[]
  onFermer: () => void
  onEnregistre: () => void
}) {
  const [code, setCode] = useState(role?.code ?? '')
  const [libelle, setLibelle] = useState(role?.libelle ?? '')
  const [description, setDescription] = useState(role?.description ?? '')
  const [exige2fa, setExige2fa] = useState(role?.exige2fa ?? false)
  const [actif, setActif] = useState(role?.actif ?? true)
  const [choisies, setChoisies] = useState<Set<number>>(new Set(role?.permissions.map((p) => p.id) ?? []))
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)
  const verrouille = role?.code === 'ADMIN_PLATEFORME'

  const basculer = (id: number) => {
    const s = new Set(choisies)
    if (s.has(id)) s.delete(id)
    else s.add(id)
    setChoisies(s)
  }

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    const corps = {
      code,
      libelle,
      description,
      module: role?.module ?? 'SOCLE',
      permissionIds: [...choisies],
      exige2fa,
      actif,
      version: role?.version,
    }
    setEnCours(true)
    try {
      if (role) await api.put(`/api/roles/${role.id}`, corps)
      else await api.post('/api/roles', corps)
      onEnregistre()
    } catch (ex) {
      setErreur(messageErreur(ex))
      setEnCours(false)
    }
  }

  // Permissions rangées par module, avec un filtre pour retrouver une permission dans une longue liste.
  const [filtre, setFiltre] = useState('')
  const terme = filtre.trim().toLowerCase()
  const parModule = new Map<string, PermissionVue[]>()
  for (const p of permissions) {
    if (terme && !`${p.libelle} ${p.code}`.toLowerCase().includes(terme)) continue
    parModule.set(p.module, [...(parModule.get(p.module) ?? []), p])
  }
  const toutModule = (liste: PermissionVue[], cocher: boolean) => {
    const s = new Set(choisies)
    liste.forEach((p) => (cocher ? s.add(p.id) : s.delete(p.id)))
    setChoisies(s)
  }
  const sensibles = permissions.filter((p) => p.sensible && choisies.has(p.id)).length

  return (
    <Dialogue titre={role ? `Modifier « ${role.libelle} »` : 'Nouveau rôle'} onFermer={onFermer} grande>
      <form onSubmit={soumettre}>
        <NoteRequis />
        <Section titre="Identification" icone="etiquette" teinte="bleu">
          {!role && (
            <label>
              <span>
                Code
                <Requis />
              </span>
              <input
                className="champ-code"
                value={code}
                onChange={(e) => setCode(e.target.value.toUpperCase())}
                placeholder="GESTIONNAIRE_STOCK"
                required
              />
            </label>
          )}
          <label>
            <span>
              Libellé
              <Requis />
            </span>
            <input value={libelle} onChange={(e) => setLibelle(e.target.value)} required placeholder="Gestionnaire de stock" />
          </label>
          <label className="pleine-largeur">
            Description
            <textarea
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              rows={2}
              placeholder="À qui ce rôle est destiné et ce qu'il permet"
            />
          </label>
        </Section>
        <fieldset className="section-formulaire teinte-violet" disabled={verrouille}>
          <legend>
            <span className="vignette vignette-petite" aria-hidden="true">
              <Icone nom="cle" taille={16} />
            </span>
            Permissions <span className="discret">({choisies.size} choisie{choisies.size > 1 ? 's' : ''}
            {sensibles > 0 && `, dont ${sensibles} sensible${sensibles > 1 ? 's' : ''}`})</span>
          </legend>
          {verrouille && (
            <p className="alerte alerte-info">Les permissions de l'administrateur de la plateforme ne se modifient pas.</p>
          )}
          <label className="filtre-permissions">
            <span className="visuellement-cache">Filtrer les permissions</span>
            <input type="search" value={filtre} onChange={(e) => setFiltre(e.target.value)} placeholder="Filtrer les permissions…" />
          </label>
          {parModule.size === 0 && <p className="discret">Aucune permission ne correspond.</p>}
          {[...parModule.entries()].map(([module, liste]) => {
            const toutes = liste.every((p) => choisies.has(p.id))
            return (
              <div key={module} className="groupe-cases">
                <h4>
                  {module}{' '}
                  <button type="button" className="lien" onClick={() => toutModule(liste, !toutes)}>
                    {toutes ? 'Tout décocher' : 'Tout cocher'}
                  </button>
                </h4>
                <div className="liste-cases">
                  {liste.map((p) => (
                    <label key={p.id} className="case">
                      <input type="checkbox" checked={choisies.has(p.id)} onChange={() => basculer(p.id)} />
                      {p.libelle} {p.sensible && <span className="pastille pastille-sensible">sensible</span>}
                    </label>
                  ))}
                </div>
              </div>
            )
          })}
        </fieldset>
        <Section titre="Sécurité et état" icone="bouclier" teinte="brique" colonnes={false}>
          <label className="case">
            <input type="checkbox" checked={exige2fa} disabled={verrouille} onChange={(e) => setExige2fa(e.target.checked)} />
            Exiger le code à 6 chiffres à la connexion
          </label>
          {role && !role.systeme && (
            <label className="case">
              <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
              Rôle actif
            </label>
          )}
        </Section>
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit" disabled={enCours}>
            {enCours ? 'Enregistrement…' : 'Enregistrer'}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}
