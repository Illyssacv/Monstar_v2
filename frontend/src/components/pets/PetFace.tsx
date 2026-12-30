import { Cat, Dog, PawPrint } from 'lucide-react'
import type { Species } from '../../api/types'

const ICONS = { DOG: Dog, CAT: Cat, OTHER: PawPrint }

export function PetFace({ species, size = 44 }: { species: Species; size?: number }) {
  const Icon = ICONS[species]
  return (
    <span className="pet-face" style={{ width: size, height: size }}>
      <Icon size={Math.round(size * 0.55)} aria-hidden="true" />
    </span>
  )
}
