import { api } from '../api/client.ts'
import { envoyerFichiers } from './envoiFichiers.ts'
import type { FichierJoint } from './types.ts'

export type EtatPoint = 'BON' | 'A_SIGNALER' | 'SANS_OBJET'

/** Points regardés, dans l'ordre où l'on fait le tour du véhicule. */
export const POINTS = {
  PNEUS: 'Pneus',
  ROUE_SECOURS: 'Roue de secours et cric',
  HUILE: 'Huile du moteur',
  EAU: 'Eau du radiateur',
  LIQUIDE_FREIN: 'Liquide de frein',
  FEUX: 'Feux et klaxon',
  CARROSSERIE: 'Carrosserie',
  VITRES: 'Vitres et rétroviseurs',
  INTERIEUR: 'Intérieur',
  PAPIERS: 'Papiers à bord',
}
export type PointControle = keyof typeof POINTS

export const LIBELLES_ETAT: Record<EtatPoint, string> = { BON: 'Bon', A_SIGNALER: 'À signaler', SANS_OBJET: 'Sans objet' }

/** Niveau de la jauge, en quarts. */
export const JAUGE = ['Vide', '1/4', '1/2', '3/4', 'Plein']

export interface Controle {
  id: number
  demandeId: number
  destination: string
  vehiculeId: number
  moment: 'DEPART' | 'RETOUR'
  faitLe: string
  auteur: string | null
  jauge: number
  /** Contrôle de départ fait plus d'une heure après l'heure prévue. */
  apresDepart: boolean
  photosOuvertes: boolean
  /** `nouveau` : bon au départ, à signaler au retour. */
  points: { point: PointControle; etat: EtatPoint; remarque: string | null; nouveau: boolean }[]
  photos: FichierJoint[]
}

/** Contrôle en cours de saisie. */
export interface SaisieControle {
  jauge: number | null
  reponses: Partial<Record<PointControle, { etat: EtatPoint; remarque: string }>>
}
export const CONTROLE_VIDE: SaisieControle = { jauge: null, reponses: {} }

/** Ce que le serveur attend ; la remarque ne part que pour un point à signaler. */
export const corpsControle = (s: SaisieControle) => ({
  jauge: s.jauge,
  points: Object.entries(s.reponses).map(([point, r]) => ({
    point,
    etat: r.etat,
    remarque: r.etat === 'A_SIGNALER' ? r.remarque : null,
  })),
})

/** Adresse des photos d'un contrôle. */
export const adressePhotos = (c: Controle) => `/api/vehicules/demandes/${c.demandeId}/controles/${c.id}/photos`

/** Envoie les photos du contrôle de retour, que le serveur a créé avec le retour. */
export async function envoyerPhotosRetour(demandeId: number, photos: File[], envoyees: Set<File>) {
  if (photos.length === 0) return
  const liste = await api.get<Controle[]>(`/api/vehicules/demandes/${demandeId}/controles`)
  const retour = liste.find((c) => c.moment === 'RETOUR')
  if (retour) await envoyerFichiers(adressePhotos(retour), photos, envoyees)
}
