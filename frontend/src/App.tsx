import type { ReactNode } from 'react'
import { Route, Routes } from 'react-router-dom'
import PageCompte from './administration/PageCompte.tsx'
import PageComptes from './administration/PageComptes.tsx'
import PageJournal from './administration/PageJournal.tsx'
import PageOrganigramme from './administration/PageOrganigramme.tsx'
import PageRoles from './administration/PageRoles.tsx'
import AvertissementInactivite from './auth/AvertissementInactivite.tsx'
import PageConnexion from './auth/PageConnexion.tsx'
import { useAuth } from './auth/useAuth.ts'
import Gabarit from './mise-en-page/Gabarit.tsx'
import Accueil from './pages/Accueil.tsx'
import PageIntrouvable from './pages/PageIntrouvable.tsx'
import PageProfil from './profil/PageProfil.tsx'

/** Page réservée : sans la permission, elle n'existe pas (le serveur refuse de toute façon). */
function Reserve({ permission, children }: { permission: string; children: ReactNode }) {
  const { aPermission } = useAuth()
  return aPermission(permission) ? children : <PageIntrouvable />
}

export default function App() {
  const { etat, chargement } = useAuth()

  if (chargement) return <p className="chargement">Chargement…</p>
  if (!etat.connecte) return <PageConnexion />

  return (
    <>
      <AvertissementInactivite />
      <Routes>
        <Route element={<Gabarit />}>
          <Route index element={<Accueil />} />
          <Route
            path="administration/organigramme"
            element={<Reserve permission="SOCLE_ORGANIGRAMME_LIRE"><PageOrganigramme /></Reserve>}
          />
          <Route
            path="administration/comptes"
            element={<Reserve permission="SOCLE_UTILISATEUR_LIRE"><PageComptes /></Reserve>}
          />
          <Route
            path="administration/comptes/:id"
            element={<Reserve permission="SOCLE_UTILISATEUR_LIRE"><PageCompte /></Reserve>}
          />
          <Route
            path="administration/roles"
            element={<Reserve permission="SOCLE_ROLE_LIRE"><PageRoles /></Reserve>}
          />
          <Route
            path="administration/journal"
            element={<Reserve permission="SOCLE_AUDIT_LIRE"><PageJournal /></Reserve>}
          />
          <Route path="profil" element={<PageProfil />} />
          <Route path="*" element={<PageIntrouvable />} />
        </Route>
      </Routes>
    </>
  )
}
