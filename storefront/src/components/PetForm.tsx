import { useState, type SubmitEvent } from 'react'
import { cleanPhone, PHONE_PATTERN, useAccount } from '../lib/account'
import { api, errorMessage } from '../lib/api'
import { isoDate, SPECIES_LABELS } from '../lib/pets'
import type { Pet, PetDetail } from '../lib/types'

/** Thêm hoặc sửa hồ sơ của bé. Chưa có họ tên, số điện thoại thì hỏi luôn, vì cửa hàng cần gọi được cho khách. */
export function PetForm({ pet, onSaved, onCancel }: { pet?: Pet; onSaved: (saved: PetDetail) => void; onCancel?: () => void }) {
  const { account, saveProfile } = useAccount()
  const needsContact = !account?.fullName || !account.phone
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = new FormData(e.currentTarget)
    const text = (name: string) => String(form.get(name) ?? '').trim() || null
    const body = {
      name: text('name'),
      species: text('species'),
      breed: text('breed'),
      sex: text('sex'),
      birthDate: text('birthDate'),
      weightKg: Number(form.get('weightKg')),
      neutered: pet?.neutered ?? null,
      allergies: text('allergies'),
      remindVaccine: form.has('remindVaccine'),
      remindFood: pet?.food ? form.has('remindFood') : null,
    }
    setBusy(true)
    setError(null)
    try {
      if (needsContact) await saveProfile({ fullName: text('fullName'), phone: cleanPhone(text('phone') ?? ''), address: account?.address ?? null })
      onSaved(pet ? await api.put<PetDetail>(`/shop/account/pets/${pet.id}`, body) : await api.post<PetDetail>('/shop/account/pets', body))
    } catch (err) {
      setError(errorMessage(err))
      setBusy(false)
    }
  }

  return (
    <form className="form pet-form" onSubmit={submit}>
      {needsContact && (
        <>
          <label>
            Họ tên của bạn
            <input name="fullName" autoComplete="name" maxLength={100} defaultValue={account?.fullName ?? ''} required />
          </label>
          <label>
            Số điện thoại
            <input
              name="phone"
              type="tel"
              autoComplete="tel-national"
              pattern={PHONE_PATTERN}
              title="Số điện thoại bắt đầu bằng 0, gồm 10–11 số"
              defaultValue={account?.phone ?? ''}
              required
            />
          </label>
        </>
      )}
      <label>
        Tên bé
        <input name="name" maxLength={50} defaultValue={pet?.name} required />
      </label>
      <label>
        Loài
        <select name="species" defaultValue={pet?.species ?? 'DOG'}>
          {Object.entries(SPECIES_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </label>
      <label>
        Cân nặng (kg)
        <input name="weightKg" type="number" inputMode="decimal" min="0.1" max="150" step="0.1" defaultValue={pet?.weightKg} required />
      </label>
      <label>
        Giống (không bắt buộc)
        <input name="breed" maxLength={50} defaultValue={pet?.breed ?? ''} />
      </label>
      <label>
        Giới tính
        <select name="sex" defaultValue={pet?.sex ?? ''}>
          <option value="">Chưa rõ</option>
          <option value="MALE">Đực</option>
          <option value="FEMALE">Cái</option>
        </select>
      </label>
      <label>
        Ngày sinh (không bắt buộc)
        <input name="birthDate" type="date" max={isoDate(new Date())} defaultValue={pet?.birthDate ?? ''} />
      </label>
      <label className="wide">
        Dị ứng (không bắt buộc)
        <input name="allergies" maxLength={200} defaultValue={pet?.allergies ?? ''} />
        <small>Người chăm sóc sẽ thấy cảnh báo này trước khi làm.</small>
      </label>
      <label className="check wide">
        <input type="checkbox" name="remindVaccine" defaultChecked={pet?.remindVaccine ?? true} />
        Nhắc lịch tiêm qua email
      </label>
      {pet?.food && (
        <label className="check wide">
          <input type="checkbox" name="remindFood" defaultChecked={pet.food.remind} />
          Nhắc mua lại {pet.food.productName}
        </label>
      )}
      {error && (
        <div className="notice notice-error wide" role="alert">
          {error}
        </div>
      )}
      <div className="detail-actions wide">
        <button type="submit" className="btn btn-main" disabled={busy}>
          {busy ? 'Đang lưu...' : 'Lưu hồ sơ'}
        </button>
        {onCancel && (
          <button type="button" className="btn btn-quiet" onClick={onCancel}>
            Thôi
          </button>
        )}
      </div>
    </form>
  )
}
