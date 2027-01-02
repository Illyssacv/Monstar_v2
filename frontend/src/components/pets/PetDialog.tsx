import { useState } from 'react'
import { api } from '../../api/client'
import type { Customer, Pet, PetDetail, Species } from '../../api/types'
import { useApi } from '../../api/useApi'
import type { InputChange } from '../../lib/form'
import { today, trimToNull } from '../../lib/format'
import { SEX_LABELS, SPECIES_LABELS } from '../../lib/pets'
import { FormDialog } from '../Dialog'
import { Field, LoadError } from '../ui'

type Values = Record<'customerId' | 'name' | 'breed' | 'sex' | 'birthDate' | 'weightKg' | 'neutered' | 'allergies' | 'staffNote' | 'remindVaccine', string>

/** Thêm hoặc sửa hồ sơ. `pet` không có `id` là thêm mới, có thể kèm sẵn `customerId`. */
export function PetDialog({ pet, onSaved, onClose }: { pet: Partial<Pet>; onSaved: (saved: PetDetail) => void; onClose: () => void }) {
  const customers = useApi<Customer[]>('/customers')
  const [species, setSpecies] = useState<Species>(pet.species ?? 'DOG')
  const [customerId, setCustomerId] = useState(String(pet.customerId ?? ''))

  async function save(v: Values) {
    const body = {
      customerId: customerId ? Number(customerId) : null,
      name: v.name,
      species,
      breed: trimToNull(v.breed),
      sex: v.sex || null,
      birthDate: v.birthDate || null,
      weightKg: Number(v.weightKg),
      neutered: v.neutered === '' ? null : v.neutered === 'true',
      allergies: trimToNull(v.allergies),
      staffNote: v.staffNote.trim(), // chuỗi rỗng là xóa ghi chú, null là giữ nguyên
      remindVaccine: v.remindVaccine === 'true',
    }
    onSaved(pet.id ? await api.put<PetDetail>(`/pets/${pet.id}`, body) : await api.post<PetDetail>('/pets', body))
  }

  return (
    <FormDialog title={pet.id ? `Sửa hồ sơ ${pet.name}` : 'Thêm thú cưng'} onSubmit={save} onClose={onClose}>
      <div className="field-wide">
        <LoadError of={customers} />
      </div>
      <Field label={pet.id ? 'Chủ' : 'Chủ *'} hint="Khách mới thì thêm ở màn hình Khách hàng trước" wide>
        <select value={customerId} required={!pet.id} onChange={(e: InputChange) => setCustomerId(e.target.value)}>
          <option value="">{pet.id && !pet.customerId ? `${pet.ownerName ?? 'Khách web'} (chưa có hồ sơ khách)` : 'Chọn khách hàng'}</option>
          {customers.data?.map((c) => (
            <option key={c.id} value={c.id}>
              {c.fullName} – {c.phone}
            </option>
          ))}
        </select>
      </Field>
      <Field label="Tên bé *">
        <input name="name" defaultValue={pet.name} maxLength={50} required data-autofocus />
      </Field>
      <Field label="Loài">
        <select value={species} onChange={(e: InputChange) => setSpecies(e.target.value as Species)}>
          {Object.entries(SPECIES_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </Field>
      <Field label="Giống">
        <input name="breed" defaultValue={pet.breed ?? ''} maxLength={50} />
      </Field>
      <Field label="Cân nặng (kg) *" hint="Quyết định giá dịch vụ">
        <input name="weightKg" type="number" min="0.1" max="150" step="0.1" defaultValue={pet.weightKg} required />
      </Field>
      <Field label="Giới tính">
        <select name="sex" defaultValue={pet.sex ?? ''}>
          <option value="">Chưa rõ</option>
          {Object.entries(SEX_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </Field>
      <Field label="Triệt sản">
        <select name="neutered" defaultValue={pet.neutered === null || pet.neutered === undefined ? '' : String(pet.neutered)}>
          <option value="">Chưa rõ</option>
          <option value="true">Rồi</option>
          <option value="false">Chưa</option>
        </select>
      </Field>
      <Field label="Ngày sinh">
        <input name="birthDate" type="date" max={today()} defaultValue={pet.birthDate ?? ''} />
      </Field>
      <Field label="Nhắc lịch tiêm">
        <select name="remindVaccine" defaultValue={String(pet.remindVaccine ?? true)}>
          <option value="true">Gửi email cho chủ</option>
          <option value="false">Không gửi</option>
        </select>
      </Field>
      <Field label="Dị ứng" hint="Hiện cảnh báo ở lịch hẹn và việc của người làm" wide>
        <input name="allergies" defaultValue={pet.allergies ?? ''} maxLength={200} />
      </Field>
      <Field label="Lưu ý nội bộ" hint="Tính cách, cách giữ bé. Khách không thấy phần này" wide>
        <input name="staffNote" defaultValue={pet.staffNote ?? ''} maxLength={200} />
      </Field>
    </FormDialog>
  )
}
