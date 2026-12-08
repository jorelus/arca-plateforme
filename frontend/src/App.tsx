import { Route, Routes } from 'react-router-dom'
import AvertissementInactivite from './auth/AvertissementInactivite.tsx'
import { useAuth } from './auth/useAuth.ts'
import PageConnexion from './auth/PageConnexion.tsx'
import Gabarit from './mise-en-page/Gabarit.tsx'
import Accueil from './pages/Accueil.tsx'
import PageIntrouvable from './pages/PageIntrouvable.tsx'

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
          <Route path="*" element={<PageIntrouvable />} />
        </Route>
      </Routes>
    </>
  )
}
