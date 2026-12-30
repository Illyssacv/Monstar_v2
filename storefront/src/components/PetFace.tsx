import { Cat, Dog, PawPrint } from 'lucide-react'
import type { Species } from '../lib/types'

const FACES = {
  DOG: { Icon: Dog, tone: 'peach' },
  CAT: { Icon: Cat, tone: 'yellow' },
  OTHER: { Icon: PawPrint, tone: 'blue' },
}

export function PetFace({ species, plain = false }: { species: Species; plain?: boolean }) {
  const { Icon, tone } = FACES[species]
  return (
    <span className="pet-face" style={{ background: plain ? '#fff' : `var(--tone-${tone})` }}>
      <Icon size={plain ? 54 : 30} strokeWidth={1.8} aria-hidden="true" />
    </span>
  )
}
