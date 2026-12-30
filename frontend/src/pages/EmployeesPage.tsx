import { useState } from 'react'
import { Plus } from 'lucide-react'
import { api, errorMessage } from '../api/client'
import type { Department, Employee, EmployeeStatus, Role } from '../api/types'
import { useApi } from '../api/useApi'
import { ROLE_LABELS } from '../auth/roles'
import { DataTable } from '../components/DataTable'
import { FormDialog } from '../components/Dialog'
import { useFeedback } from '../components/FeedbackContext'
import { Badge, Field, LoadError, PageHeader, RowActions } from '../components/ui'
import { trimToNull } from '../lib/format'
import { DEPARTMENT_LABELS, DEPARTMENTS, EMPLOYEE_STATUS } from '../lib/labels'

interface FormFields {
  fullName: string
  username: string
  password: string
  role: Role
  phone: string
  email: string
  status?: EmployeeStatus // chỉ có khi sửa
}

type Checked = Partial<Record<Department, string>> // ô không tích thì không có trong form

/** UC-04 Quản lý nhân viên & tài khoản (Manager). */
export default function EmployeesPage() {
  const feedback = useFeedback()
  const [showAll, setShowAll] = useState(false)
  const [editing, setEditing] = useState<Partial<Employee> | null>(null)
  const employees = useApi<Employee[]>(showAll ? '/employees?all=true' : '/employees')

  async function save(values: FormFields & Checked) {
    const body = {
      fullName: values.fullName.trim(),
      username: values.username.trim(),
      password: values.password || null, // null khi sửa = giữ mật khẩu cũ
      role: values.role,
      phone: trimToNull(values.phone),
      email: trimToNull(values.email),
      status: values.status ?? 'ACTIVE',
      departments: DEPARTMENTS.filter((d) => values[d]),
    }
    const saved = editing?.id
      ? await api.put<Employee>(`/employees/${editing.id}`, body)
      : await api.post<Employee>('/employees', body)
    setEditing(null)
    feedback.success(`Đã lưu nhân viên: ${saved.fullName}`)
    employees.reload()
  }

  async function lock(e: Employee) {
    const ok = await feedback.confirm({
      title: 'Khóa tài khoản',
      message: `Khóa tài khoản ${e.username}? Nhân viên sẽ bị đăng xuất ngay.`,
      action: 'Khóa tài khoản',
    })
    if (!ok) return
    try {
      await api.delete(`/employees/${e.id}`)
      feedback.success(`Đã khóa tài khoản ${e.username}`)
      employees.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  return (
    <>
      <PageHeader title="Nhân viên">
        <button type="button" className="btn btn-primary" onClick={() => setEditing({})}>
          <Plus size={16} aria-hidden="true" />
          Thêm nhân viên
        </button>
      </PageHeader>

      <label className="check">
        <input type="checkbox" checked={showAll} onChange={(e) => setShowAll(e.target.checked)} />
        Hiện cả tài khoản đã khóa
      </label>

      <LoadError of={employees} />
      <DataTable
        rows={employees.data}
        loading={employees.loading}
        empty="Chưa có nhân viên"
        columns={[
          { header: 'Họ tên', cell: (e) => <span className="strong">{e.fullName}</span> },
          { header: 'Tài khoản', cell: (e) => e.username },
          { header: 'Vai trò', cell: (e) => ROLE_LABELS[e.role] },
          { header: 'Bộ phận', cell: (e) => e.departments.map((d) => DEPARTMENT_LABELS[d]).join(', ') || null },
          { header: 'SĐT', cell: (e) => e.phone, nowrap: true },
          { header: 'Email', cell: (e) => e.email },
          { header: 'Trạng thái', cell: (e) => <Badge of={EMPLOYEE_STATUS[e.status]} /> },
          {
            header: 'Thao tác',
            numeric: true,
            cell: (e) => (
              <RowActions
                onEdit={() => setEditing(e)}
                onDelete={e.status === 'ACTIVE' ? () => lock(e) : undefined}
                deleteLabel="Khóa"
              />
            ),
          },
        ]}
      />

      {editing && (
        <FormDialog
          title={editing.id ? `Sửa nhân viên #${editing.id}` : 'Thêm nhân viên'}
          onSubmit={save}
          onClose={() => setEditing(null)}
        >
          <Field label="Họ tên *">
            <input name="fullName" defaultValue={editing.fullName} required />
          </Field>
          <Field label="Tên đăng nhập *">
            <input
              name="username"
              autoComplete="off"
              defaultValue={editing.username}
              readOnly={Boolean(editing.id)}
              required
            />
          </Field>
          <Field
            label={editing.id ? 'Mật khẩu mới' : 'Mật khẩu *'}
            hint={editing.id ? 'Để trống = giữ mật khẩu cũ' : 'Mật khẩu tạm, tối thiểu 8 ký tự'}
          >
            <input
              name="password"
              type="password"
              autoComplete="new-password"
              minLength={8}
              required={!editing.id}
            />
          </Field>
          <Field label="Vai trò" hint="Quyền dùng các màn hình">
            <select name="role" defaultValue={editing.role ?? 'ASSISTANT'}>
              {Object.entries(ROLE_LABELS).map(([value, label]) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </select>
          </Field>
          <fieldset className="field field-wide checks">
            <legend>Bộ phận</legend>
            {DEPARTMENTS.map((d) => (
              <label key={d} className="check">
                <input name={d} type="checkbox" defaultChecked={editing.departments?.includes(d)} />
                {DEPARTMENT_LABELS[d]}
              </label>
            ))}
          </fieldset>
          <Field label="Số điện thoại">
            <input name="phone" type="tel" defaultValue={editing.phone ?? ''} />
          </Field>
          <Field label="Email" hint="Nhận thêm mã vào ca, nếu cửa hàng đã cài email">
            <input name="email" type="email" defaultValue={editing.email ?? ''} />
          </Field>
          {editing.id && (
            <Field label="Trạng thái">
              <select name="status" defaultValue={editing.status}>
                {Object.entries(EMPLOYEE_STATUS).map(([value, { label }]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </select>
            </Field>
          )}
        </FormDialog>
      )}
    </>
  )
}
