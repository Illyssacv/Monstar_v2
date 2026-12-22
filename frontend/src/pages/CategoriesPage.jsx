import { useState } from 'react'
import { Plus } from 'lucide-react'
import { api } from '../api/client'
import { useApi } from '../api/useApi'
import { DataTable } from '../components/DataTable'
import { FormDialog } from '../components/Dialog'
import { useFeedback } from '../components/FeedbackContext'
import { Field, LoadError, PageHeader, RowActions } from '../components/ui'
import { trimToNull } from '../lib/format'

/** UC-03 Quản lý danh mục (Manager). */
export default function CategoriesPage() {
  const feedback = useFeedback()
  const categories = useApi('/categories')
  const [editing, setEditing] = useState(null)

  async function save(values) {
    const body = { name: values.name.trim(), description: trimToNull(values.description) }
    const saved = editing.id
      ? await api.put(`/categories/${editing.id}`, body)
      : await api.post('/categories', body)
    setEditing(null)
    feedback.success(`Đã lưu danh mục: ${saved.name}`)
    categories.reload()
  }

  async function remove(c) {
    const ok = await feedback.confirm({
      title: 'Xóa danh mục',
      message: `Xóa danh mục "${c.name}"?`,
      action: 'Xóa danh mục',
    })
    if (!ok) return
    try {
      await api.delete(`/categories/${c.id}`)
      feedback.success(`Đã xóa danh mục: ${c.name}`)
      categories.reload()
    } catch (err) {
      feedback.error(err.message)
    }
  }

  return (
    <>
      <PageHeader title="Danh mục">
        <button type="button" className="btn btn-primary" onClick={() => setEditing({})}>
          <Plus size={16} aria-hidden="true" />
          Thêm danh mục
        </button>
      </PageHeader>

      <LoadError of={categories} />
      <DataTable
        rows={categories.data}
        loading={categories.loading}
        empty="Chưa có danh mục"
        columns={[
          { header: 'ID', cell: (c) => c.id },
          { header: 'Tên danh mục', cell: (c) => <span className="strong">{c.name}</span> },
          { header: 'Mô tả', cell: (c) => c.description },
          {
            header: 'Thao tác',
            numeric: true,
            cell: (c) => <RowActions onEdit={() => setEditing(c)} onDelete={() => remove(c)} />,
          },
        ]}
      />

      {editing && (
        <FormDialog
          title={editing.id ? `Sửa danh mục #${editing.id}` : 'Thêm danh mục'}
          onSubmit={save}
          onClose={() => setEditing(null)}
        >
          <Field label="Tên danh mục *" wide>
            <input name="name" defaultValue={editing.name} required />
          </Field>
          <Field label="Mô tả" wide>
            <input name="description" defaultValue={editing.description ?? ''} />
          </Field>
        </FormDialog>
      )}
    </>
  )
}
