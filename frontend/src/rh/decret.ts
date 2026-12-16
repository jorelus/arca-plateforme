/**
 * Articles du décret du 17 mai 2005 portant révision du statut général de la Fonction publique
 * (Le Moniteur) sur les congés, cités sur le formulaire et la feuille de congé. Texte repris du
 * Journal officiel (copie NATLEX de l'OIT), coquilles d'origine corrigées.
 */
export interface Article {
  numero: string
  texte: string[]
}

export const TITRE_DECRET = 'Décret du 17 mai 2005 portant révision du statut général de la Fonction publique'

/** Congés des fonctionnaires : articles 107 à 110 (ceux que cite le formulaire papier). */
export const ARTICLES_FONCTIONNAIRES: Article[] = [
  {
    numero: '107',
    texte: [
      'Le fonctionnaire en activité a droit : a) au congé annuel ; b) au congé de formation ; c) au congé de maladie ; d) au congé de maternité et de paternité ; e) au congé de présence parentale.',
    ],
  },
  {
    numero: '108',
    texte: [
      "Les congés sont programmés, selon le cas, suivant un calendrier arrêté par l'administration à laquelle est affecté le fonctionnaire.",
    ],
  },
  {
    numero: '109',
    texte: [
      "Le fonctionnaire peut aussi se voir accorder des autorisations d'absence, sous réserve des nécessités du service. Ces jours de congé sont imputés sur les droits à des congés annuels.",
    ],
  },
  {
    numero: '110',
    texte: [
      'Le congé annuel a une durée établie comme suit : a) quinze (15) jours ouvrables pendant les cinq premières années de service ; b) vingt (20) jours ouvrables de la sixième à la dixième année de service ; c) vingt-cinq (25) jours ouvrables à partir de la onzième année de service.',
    ],
  },
]

/** Agents contractuels : articles 13 à 14, et la règle appliquée par l'ARCA. */
export const ARTICLES_CONTRACTUELS: Article[] = [
  {
    numero: '13',
    texte: [
      "Les agents publics titulaires d'un contrat sont des contractuels au service de l'administration pour une durée de temps limitée prévue par le contrat.",
    ],
  },
  {
    numero: '13-1',
    texte: ["Le contrat de droit public précise les conditions d'un emploi correspondant à la spécialité du service."],
  },
  {
    numero: '14',
    texte: [
      "Le contrat de droit public liant un agent public à une institution est fait pour une durée comprise dans les limites de l'exercice fiscal en cours. Toute reconduction de ce contrat doit être faite de manière expresse.",
    ],
  },
]

export const REGLE_ARCA_CONTRACTUELS =
  "Règle de l'ARCA : l'agent contractuel bénéficie de la même échelle de congé annuel que le fonctionnaire (art. 110). Le consultant a les jours prévus par son contrat ; le stagiaire n'a pas de congé annuel. Les jours d'un exercice sont utilisables à la date anniversaire de l'entrée en service, au plus tôt un an après l'entrée (Code du travail, art. 123) ; avant, seuls les jours restants de l'exercice passé le sont. Le cumul ne dépasse pas deux exercices (Code du travail, art. 130) ; l'agent contractuel a droit au congé annuel dès le troisième mois après la signature de son contrat (date du contrat inscrite au dossier) ; son contrat ne dure qu'un exercice, même renouvelé (art. 14), il n'a donc pas de cumul : ses jours non pris ne se reportent pas."

/** Article propre à chaque autre type de congé, selon le code du type. */
export const ARTICLES_PAR_TYPE: Record<string, Article[]> = {
  MALADIE: [
    {
      numero: '120',
      texte: [
        'Le congé de maladie n’excède pas un (1) mois sur une durée de douze (12) mois de service. Toutefois, les agents absents sont tenus de motiver leur absence dans un délai de soixante-douze (72) heures. Passé ce délai, ils doivent présenter un certificat médical justificatif.',
      ],
    },
  ],
  MATERNITE: [
    {
      numero: '121',
      texte: ['Le congé de maternité est accordé pour une période de douze (12) semaines.'],
    },
    {
      numero: '122',
      texte: [
        "À moins d'un avis médical contraire, le congé prénatal prend effet deux (2) semaines avant la date présumée de l'accouchement. Le congé postnatal a une durée de dix (10) semaines après la date de l'accouchement.",
      ],
    },
  ],
  PATERNITE: [
    {
      numero: '122-1',
      texte: [
        "Un congé de paternité de cinq (5) jours ouvrables est accordé à tout fonctionnaire de sexe masculin à l'issue de l'accouchement de son épouse ou de sa compagne vivant maritalement avec lui.",
      ],
    },
  ],
  PRESENCE_PARENTALE: [
    {
      numero: '124',
      texte: [
        "Tout fonctionnaire peut solliciter un congé de présence parentale lorsque la maladie ou l'accident d'un enfant ou d'un parent à charge nécessite sa présence auprès de lui.",
      ],
    },
    {
      numero: '125',
      texte: [
        "Le congé de présence parentale est de droit en cas de décès d'un enfant, de l'époux ou de l'épouse, du père ou de la mère, du beau-père et de la belle-mère du fonctionnaire.",
      ],
    },
    {
      numero: '126',
      texte: [
        "Le congé de présence parentale est accordé, en fonction de l'appréciation du cas, pour une période maximale de cinq (5) jours ouvrables non renouvelable. La durée du congé de présence parentale n'est pas imputable sur la durée du congé annuel.",
      ],
    },
  ],
  FORMATION: [
    {
      numero: '111',
      texte: ["L'administration octroie au fonctionnaire un congé de formation décidé dans l'intérêt du service."],
    },
    {
      numero: '115',
      texte: [
        "La formation pour les besoins du service est garantie aux fonctionnaires de plus de deux (2) ans de service. Sa durée n'est pas imputable à la durée du congé annuel.",
      ],
    },
    {
      numero: '116',
      texte: [
        "Le fonctionnaire peut solliciter un congé d'une durée maximale de deux ans pour formation à titre personnel. Ledit congé est imputable sur le salaire du fonctionnaire et affecte son droit à la retraite.",
      ],
    },
  ],
}

/** Articles à citer pour un type : 107 à 110 toujours, puis ceux du type s'il en a. */
export function articlesDuType(code: string | null | undefined): Article[] {
  return [...ARTICLES_FONCTIONNAIRES, ...((code && ARTICLES_PAR_TYPE[code]) || [])]
}
