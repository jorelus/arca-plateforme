import { useRef, useState, type PointerEvent } from 'react'
import { Requis } from '../composants/Formulaire.tsx'

const LARGEUR = 600
const HAUTEUR = 200

/** Cadre où la personne signe au doigt, au stylet ou à la souris. Rend une image PNG, ou `null` tant qu'il est vide. */
export default function CadreSignature({ onChange }: { onChange: (image: string | null) => void }) {
  const toile = useRef<HTMLCanvasElement>(null)
  const enCours = useRef(false)
  const [vide, setVide] = useState(true)

  // Le cadre s'adapte à l'écran, mais l'image garde toujours la même taille.
  const point = (e: PointerEvent) => {
    const r = toile.current!.getBoundingClientRect()
    return [((e.clientX - r.left) * LARGEUR) / (r.width || LARGEUR), ((e.clientY - r.top) * HAUTEUR) / (r.height || HAUTEUR)] as const
  }
  const commencer = (e: PointerEvent) => {
    const c = toile.current?.getContext('2d')
    if (!c || (e.pointerType === 'mouse' && e.button !== 0)) return
    // Le trait continue si le doigt sort un instant du cadre.
    toile.current?.setPointerCapture?.(e.pointerId)
    enCours.current = true
    c.lineWidth = 3
    c.lineCap = 'round'
    c.lineJoin = 'round'
    c.strokeStyle = '#10253f'
    c.beginPath()
    c.moveTo(...point(e))
  }
  const tracer = (e: PointerEvent) => {
    if (!enCours.current) return
    const c = toile.current!.getContext('2d')!
    c.lineTo(...point(e))
    c.stroke()
    setVide(false)
  }
  const finir = () => {
    if (!enCours.current) return
    enCours.current = false
    if (!vide) onChange(toile.current!.toDataURL('image/png'))
  }
  const effacer = () => {
    toile.current?.getContext('2d')?.clearRect(0, 0, LARGEUR, HAUTEUR)
    setVide(true)
    onChange(null)
  }
  return (
    <div className="cadre-signature pleine-largeur">
      <span className="cadre-signature-titre">
        Signature <Requis />
      </span>
      <canvas
        ref={toile}
        width={LARGEUR}
        height={HAUTEUR}
        role="img"
        aria-label="Cadre de signature"
        onPointerDown={commencer}
        onPointerMove={tracer}
        onPointerUp={finir}
        onPointerCancel={finir}
      />
      <div className="cadre-signature-bas">
        <span className="aide">Signez ici au doigt, au stylet ou à la souris.</span>
        <button type="button" className="lien" disabled={vide} onClick={effacer}>
          Effacer
        </button>
      </div>
    </div>
  )
}
