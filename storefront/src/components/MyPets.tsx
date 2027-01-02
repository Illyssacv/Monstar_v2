import { useEffect, useRef, useState } from 'react'
import { api, errorMessage } from '../lib/api'
import { describePet, isoDate, showDate, when } from '../lib/pets'
import { useShop } from '../lib/shop'
import type { PetDetail } from '../lib/types'
import { PetFace } from './PetFace'
import { PetForm } from './PetForm'

/** Hồ sơ các bé của tài khoản, sổ tiêm do cửa hàng ghi. */
export function MyPets() {
  const { petServices } = useShop()
  const [pets, setPets] = useState<PetDetail[] | null>(null)
  const [editing, setEditing] = useState<number | 'new' | null>(null)
  const [removing, setRemoving] = useState<PetDetail['pet'] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const dialog = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    api.get<PetDetail[]>('/shop/account/pets').then(setPets, (err: unknown) => setError(errorMessage(err)))
  }, [])
  // Cửa hàng chưa có dịch vụ và khách chưa có hồ sơ nào thì không cần phần này
  if (!error && (!pets || (pets.length === 0 && !petServices?.services.length))) return null

  function saved(p: PetDetail) {
    setPets((list) => (list?.some((x) => x.pet.id === p.pet.id) ? list.map((x) => (x.pet.id === p.pet.id ? p : x)) : [...(list ?? []), p]))
    setEditing(null)
  }

  async function remove() {
    dialog.current?.close()
    if (!removing) return
    setError(null)
    try {
      await api.delete(`/shop/account/pets/${removing.id}`)
      setPets((list) => list?.filter((x) => x.pet.id !== removing.id) ?? null)
    } catch (err) {
      setError(errorMessage(err))
    }
  }

  return (
    <>
      <div className="section-head">
        <h2>Bé nhà bạn</h2>
        {editing !== 'new' && (
          <button type="button" className="btn btn-quiet" onClick={() => setEditing('new')}>
            Thêm bé
          </button>
        )}
      </div>
      {error && (
        <div className="notice notice-error" role="alert">
          {error}
        </div>
      )}
      {editing === 'new' && (
        <div className="panel">
          <PetForm onSaved={saved} onCancel={() => setEditing(null)} />
        </div>
      )}
      {pets?.length === 0 && editing !== 'new' && <p className="muted">Thêm hồ sơ để đặt lịch nhanh và được nhắc lịch tiêm.</p>}
      <div className="cards">
        {pets?.map(({ pet: p, vaccinations, history }) => (
          <article key={p.id} className="pet-card">
            <div className="pet-card-head">
              <PetFace species={p.species} />
              <div>
                <h3>{p.name}</h3>
                <span className="muted">{describePet(p)}</span>
              </div>
              {editing !== p.id && (
                <>
                  <button type="button" className="btn btn-quiet" aria-label={`Sửa hồ sơ ${p.name}`} onClick={() => setEditing(p.id)}>
                    Sửa
                  </button>
                  <button
                    type="button"
                    className="btn btn-quiet btn-danger"
                    aria-label={`Xóa hồ sơ ${p.name}`}
                    onClick={() => {
                      setRemoving(p)
                      dialog.current?.showModal()
                    }}
                  >
                    Xóa
                  </button>
                </>
              )}
            </div>
            {editing === p.id ? (
              <PetForm pet={p} onSaved={saved} onCancel={() => setEditing(null)} />
            ) : (
              <>
                {p.allergies && <p className="notice notice-error">Dị ứng: {p.allergies}</p>}
                <ul>
                  {vaccinations
                    .filter((v) => v.latest)
                    .map((v) => (
                      <li key={v.id}>
                        <span>{v.name}</span>
                        <span className="muted">
                          {v.nextOn ? `${v.nextOn < isoDate(new Date()) ? 'Quá hạn từ' : 'Mũi tới'} ${showDate(v.nextOn)}` : `Đã tiêm ${showDate(v.givenOn)}`}
                        </span>
                      </li>
                    ))}
                  {history.slice(0, 3).map((a) => (
                    <li key={`a-${a.id}`}>
                      <span>{a.services.map((s) => s.name).join(', ')}</span>
                      <span className="muted">
                        {when(a)}
                        {a.resultNote && `. ${a.resultNote}`}
                      </span>
                    </li>
                  ))}
                </ul>
              </>
            )}
          </article>
        ))}
      </div>
      <dialog ref={dialog} aria-labelledby="remove-pet-title">
        <h2 id="remove-pet-title">Xóa hồ sơ của {removing?.name}?</h2>
        <p>Sổ tiêm và lịch sử dịch vụ của bé sẽ không xem lại được trên web.</p>
        <div className="dialog-actions">
          <button type="button" className="btn btn-quiet" onClick={() => dialog.current?.close()}>
            Giữ lại
          </button>
          <button type="button" className="btn btn-main btn-danger-solid" onClick={remove}>
            Xóa hồ sơ
          </button>
        </div>
      </dialog>
    </>
  )
}
