/** Petites icônes au trait (24 × 24), dessinées ici pour ne dépendre d'aucune bibliothèque. */
const TRACES = {
  personne: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm-7 8a7 7 0 0 1 14 0',
  telephone:
    'M5 4h3l2 5-2.5 1.5a11 11 0 0 0 6 6L15 14l5 2v3a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2Z',
  mallette: 'M4 8h16v11H4zM9 8V6a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M4 13h16',
  diplome: 'M2 9l10-5 10 5-10 5-10-5Zm4 2v5c0 1.5 3 3 6 3s6-1.5 6-3v-5M22 9v6',
  frise: 'M6 3v18M6 7h9l3 3-3 3H6M6 16h6',
  calendrier: 'M4 6h16v14H4zM4 10h16M8 3v5M16 3v5M8 14h3v3H8z',
  dossier: 'M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z',
  badge: 'M5 3h14v18H5zM9 7h6M12 11a2 2 0 1 0 0 4 2 2 0 0 0 0-4Zm-3 7a3 3 0 0 1 6 0',
  courriel: 'M3 6h18v12H3zM3 6l9 7 9-7',
  matricule: 'M4 7h16M4 12h16M4 17h10M8 4v16',
  sablier: 'M7 3h10M7 21h10M8 3c0 5 8 5 8 9s-8 4-8 9M16 3c0 5-8 5-8 9',
  entree: 'M10 17l5-5-5-5M15 12H3M14 4h5a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1h-5',
  cle: 'M14 10a4 4 0 1 0-3.5 4L9 16v2H7v2H4v-3l6.5-6.5A4 4 0 0 0 14 10Zm2-2h.01',
  banque: 'M3 10l9-6 9 6M5 10v8M9.5 10v8M14.5 10v8M19 10v8M3 20h18',
} as const

export type NomIcone = keyof typeof TRACES

export default function Icone({ nom, taille = 20 }: { nom: NomIcone; taille?: number }) {
  return (
    <svg
      className="icone"
      width={taille}
      height={taille}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={1.8}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={TRACES[nom]} />
    </svg>
  )
}
