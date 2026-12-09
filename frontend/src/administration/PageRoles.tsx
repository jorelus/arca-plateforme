import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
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
    try {
      if (role) await api.put(`/api/roles/${role.id}`, corps)
      else await api.post('/api/roles', corps)
      onEnregistre()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre={role ? `Modifier « ${role.libelle} »` : 'Nouveau rôle'} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        {!role && (
          <label>
            Code
            <input value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} placeholder="GESTIONNAIRE_STOCK" required />
          </label>
        )}
        <label>
          Libellé
          <input value={libelle} onChange={(e) => setLibelle(e.target.value)} required />
        </label>
        <label>
          Description
          <textarea value={description} onChange={(e) => setDescription(e.target.value)} rows={2} />
        </label>
        {verrouille && (
          <p className="aide">Les permissions de l'administrateur de la plateforme ne se modifient pas.</p>
        )}
        <fieldset disabled={verrouille}>
          <legend>Permissions</legend>
          {permissions.map((p) => (
            <label key={p.id} className="case">
              <input type="checkbox" checked={choisies.has(p.id)} onChange={() => basculer(p.id)} />
              {p.libelle} {p.sensible && <span className="pastille pastille-sensible">sensible</span>}
            </label>
          ))}
          <label className="case">
            <input type="checkbox" checked={exige2fa} onChange={(e) => setExige2fa(e.target.checked)} />
            Exiger le code à 6 chiffres à la connexion
          </label>
          {role && !role.systeme && (
            <label className="case">
              <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
              Rôle actif
            </label>
          )}
        </fieldset>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}
