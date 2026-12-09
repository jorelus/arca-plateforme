import { Route, Routes } from 'react-router-dom'
import Gabarit from './mise-en-page/Gabarit.tsx'
import Accueil from './pages/Accueil.tsx'
import PageIntrouvable from './pages/PageIntrouvable.tsx'

export default function App() {
  return (
    <Routes>
      <Route element={<Gabarit />}>
        <Route index element={<Accueil />} />
        <Route path="*" element={<PageIntrouvable />} />
      </Route>
    </Routes>
  )
}
