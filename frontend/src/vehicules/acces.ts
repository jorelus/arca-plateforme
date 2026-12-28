import { useEffect, useState } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'

/** Permissions qui ouvrent chaque partie du module Véhicules. « Mes missions » est ouvert à tous. */
export const ACCES_VEHICULES = {
  demander: ['VEHICULES_DEMANDE_CREER'],
  demandes: ['VEHICULES_DEMANDE_CREER', 'VEHICULES_DEMANDE_VALIDER', 'VEHICULES_GERER', 'VEHICULES_CONSULTER'],
  /** Bons de carburant : ceux de son entité, et les siens pour la Direction générale. */
  mesBons: ['VEHICULES_BONS_ENTITE', 'VEHICULES_CONSULTER'],
  /** Le directeur dont relève le parc le voit aussi : le serveur dit s'il s'agit bien de lui. */
  parc: ['VEHICULES_GERER', 'VEHICULES_CONSULTER', 'VEHICULES_DEMANDE_VALIDER'],
}

export interface AccesVehicules {
  gerer: boolean
  consulter: boolean
  demander: boolean
  valider: boolean
  /** Service qui gère le parc, quand le rôle de gestionnaire de l'agent porte sur une autre entité. */
  serviceDuParc?: string | null
  /** Directeur dont relève le parc. */
  diriger?: boolean
  /** Peut déclarer un accident ou une panne pour tout véhicule du parc : la logistique et le directeur dont elle relève. */
  declarer?: boolean
  /** Peut enregistrer un véhicule : la logistique ou le directeur dont elle relève. */
  enregistrer?: boolean
}

const AUCUN: AccesVehicules = { gerer: false, consulter: false, demander: false, valider: false }

/**
 * Ce que l'agent connecté peut ouvrir. Tous les directeurs ont la même permission, mais seul celui
 * dont relève la logistique voit le parc : la réponse vient donc du serveur.
 */
export function useAccesVehicules(): AccesVehicules {
  const { aPermission } = useAuth()
  const concerne = ACCES_VEHICULES.parc.some((p) => aPermission(p))
  const [acces, setAcces] = useState<AccesVehicules>(AUCUN)
  useEffect(() => {
    if (!concerne) return
    let annule = false
    api
      .get<AccesVehicules>('/api/vehicules/acces')
      .then((a) => !annule && setAcces(a))
      .catch(() => undefined)
    return () => {
      annule = true
    }
  }, [concerne])
  return concerne ? acces : AUCUN
}
