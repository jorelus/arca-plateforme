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
  ordinateur: 'M4 5h16v11H4zM2 20h20M10 16v4M14 16v4',
  outil: 'M14.7 6.3a4 4 0 0 0-5.4 5.4L3 18l3 3 6.3-6.3a4 4 0 0 0 5.4-5.4l-2.5 2.5-2.5-.5-.5-2.5Z',
  etiquette: 'M3 12V4h8l9 9-8 8-9-9ZM7.5 7.5h.01',
  lieu: 'M12 21s-7-6.2-7-11a7 7 0 0 1 14 0c0 4.8-7 11-7 11Zm0-8.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Z',
  argent: 'M3 7h18v10H3zM12 9.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5ZM6 10v4M18 10v4',
  horloge: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18Zm0-13v4l3 2',
  document: 'M6 3h8l4 4v14H6zM14 3v4h4M9 12h6M9 16h6',
  alerte: 'M12 4 2 20h20L12 4Zm0 6v4m0 3h.01',
  reglages: 'M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0M14 4v4M8 10v4M16 16v4',
  bouclier: 'M12 3 4 6v6c0 5 3.5 8 8 9 4.5-1 8-4 8-9V6l-8-3Zm-3 9 2 2 4-4',
  reseau: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18ZM3 12h18M12 3c2.5 3 2.5 15 0 18M12 3c-2.5 3-2.5 15 0 18',
  puce: 'M7 7h10v10H7zM9 3v4M15 3v4M9 17v4M15 17v4M3 9h4M3 15h4M17 9h4M17 15h4',
  utilisateurs: 'M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7Zm-6 9a6 6 0 0 1 12 0M16 4a3.5 3.5 0 0 1 0 7M18 14a6 6 0 0 1 3 6',
  valide: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18Zm-4-9 3 3 5-6',
  plage: 'M3 20h18M5 20c0-4 3-7 7-7s7 3 7 7M12 3v2M4.5 6.5 6 8M19.5 6.5 18 8',
  vehicule: 'M3 13l2-6h12l3 6v5H3zM3 13h17M7 18v2M17 18v2M7 15.5h.01M16 15.5h.01',
  carburant: 'M4 21V5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v16M3 21h12M7 7h4v4H7zM14 12h2a2 2 0 0 1 2 2v3a1.5 1.5 0 0 0 3 0V9l-3-3',
  commentaire: 'M4 5h16v11H9l-5 4V5Z',
} as const

export type NomIcone = keyof typeof TRACES

/** Icône au trait, de la couleur du texte ; cachée aux lecteurs d'écran, car toujours à côté d'un libellé. */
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
