import { ARTICLES_CONTRACTUELS, articlesDuType, REGLE_ARCA_CONTRACTUELS, TITRE_DECRET, type Article } from './decret.ts'

/** Liste d'articles, avec leurs paragraphes. */
function Articles({ articles }: { articles: Article[] }) {
  return (
    <dl className="articles-decret">
      {articles.map((a) => (
        <div key={a.numero}>
          <dt>Article {a.numero}</dt>
          {a.texte.map((t, i) => (
            <dd key={i}>{t}</dd>
          ))}
        </div>
      ))}
    </dl>
  )
}

/**
 * Extraits du décret de 2005 sur les congés : fonctionnaires (art. 107 à 110, plus ceux du type
 * demandé), puis agents contractuels (art. 13 à 14) et la règle de l'ARCA.
 */
export default function ExtraitDecret({ codeType }: { codeType?: string | null }) {
  return (
    <div className="extrait-decret">
      <p className="extrait-decret-titre">{TITRE_DECRET}</p>
      <h3>Congés des fonctionnaires</h3>
      <Articles articles={articlesDuType(codeType)} />
      <h3>Agents contractuels</h3>
      <Articles articles={ARTICLES_CONTRACTUELS} />
      <p className="extrait-decret-regle">{REGLE_ARCA_CONTRACTUELS}</p>
    </div>
  )
}
