import { useState } from 'react'
import type { Department, Employee, Role } from '../../api/types'
import { useApi } from '../../api/useApi'
import { useAuth } from '../../auth/AuthContext'
import { ROLE_LABELS } from '../../auth/roles'
import { DEPARTMENT_LABELS, DEPARTMENTS } from '../../lib/labels'
import { LoadError } from '../ui'

interface Props {
  picked: number[]
  onChange: (ids: number[]) => void
}

/** Chọn nhân viên, lọc theo tên, vai trò và bộ phận. Người đã chọn vẫn giữ khi đổi bộ lọc. */
export function RecipientPicker({ picked, onChange }: Props) {
  const me = useAuth().user?.employeeId
  const employees = useApi<Employee[]>('/employees')
  const [name, setName] = useState('')
  const [role, setRole] = useState<Role | ''>('')
  const [department, setDepartment] = useState<Department | ''>('')

  const others = employees.data?.filter((e) => e.id !== me) ?? []
  const word = name.trim().toLowerCase()
  const shown = others.filter(
    (e) =>
      (!word || e.fullName.toLowerCase().includes(word)) &&
      (!role || e.role === role) &&
      (!department || e.departments.includes(department)),
  )
  const allShownPicked = shown.length > 0 && shown.every((e) => picked.includes(e.id))
  const without = (ids: number[]) => picked.filter((id) => !ids.includes(id))
  const shownIds = shown.map((e) => e.id)

  return (
    <>
      <LoadError of={employees} />
      <div className="toolbar">
        <input
          className="grow"
          type="search"
          aria-label="Tìm theo tên"
          placeholder="Tìm theo tên"
          value={name}
          onChange={(e) => setName(e.target.value)}
          onKeyDown={(e) => e.key === 'Enter' && e.preventDefault()} // Enter để tìm, không gửi thông báo
        />
        <select aria-label="Lọc theo vai trò" value={role} onChange={(e) => setRole(e.target.value as Role | '')}>
          <option value="">Mọi vai trò</option>
          {Object.entries(ROLE_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
        <select aria-label="Lọc theo bộ phận" value={department} onChange={(e) => setDepartment(e.target.value as Department | '')}>
          <option value="">Mọi bộ phận</option>
          {DEPARTMENTS.map((d) => (
            <option key={d} value={d}>
              {DEPARTMENT_LABELS[d]}
            </option>
          ))}
        </select>
      </div>
      <div className="recipient-list">
        {employees.data && shown.length === 0 && <p className="empty">Không có nhân viên phù hợp</p>}
        {shown.length > 0 && (
          <label className="check strong">
            <input
              type="checkbox"
              checked={allShownPicked}
              onChange={() => onChange(allShownPicked ? without(shownIds) : [...without(shownIds), ...shownIds])}
            />
            Chọn cả {shown.length} người trong danh sách
          </label>
        )}
        {shown.map((e) => (
          <label key={e.id} className="check">
            <input
              type="checkbox"
              checked={picked.includes(e.id)}
              onChange={(ev) => onChange(ev.target.checked ? [...picked, e.id] : without([e.id]))}
            />
            <span>
              {e.fullName}
              <span className="muted small"> {[ROLE_LABELS[e.role], ...e.departments.map((d) => DEPARTMENT_LABELS[d])].join(' · ')}</span>
            </span>
          </label>
        ))}
      </div>
      <span className="muted small">Đã chọn {picked.length} người</span>
    </>
  )
}
