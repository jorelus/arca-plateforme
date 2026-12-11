import { LIBELLES_STATUT_CERTIFICAT, LIBELLES_STATUT_COMPAGNIE, type StatutCertificat, type StatutCompagnie } from './types.ts'

export function PastilleCompagnie({ statut }: { statut: StatutCompagnie }) {
  return <span className={`pastille pastille-${statut.toLowerCase()}`}>{LIBELLES_STATUT_COMPAGNIE[statut]}</span>
}

export function PastilleCertificat({ statut }: { statut: StatutCertificat }) {
  return <span className={`pastille pastille-${statut.toLowerCase()}`}>{LIBELLES_STATUT_CERTIFICAT[statut]}</span>
}
