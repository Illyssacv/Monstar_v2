import { useState, type SubmitEvent } from 'react'
import { Plus } from 'lucide-react'
import { api, errorMessage, qs } from '../api/client'
import type { Category, Product } from '../api/types'
import { useApi } from '../api/useApi'
import { useAuth } from '../auth/AuthContext'
import { DataTable, type Column } from '../components/DataTable'
import { ProductImages } from '../components/ProductImages'
import { FormDialog } from '../components/Dialog'
import { useFeedback } from '../components/FeedbackContext'
import { Field, LoadError, MoneyInput, PageHeader, Price, RowActions } from '../components/ui'
import { number, parseMoney, trimToNull } from '../lib/format'

interface FormFields {
  categoryId: string
  name: string
  barcode: string
  price: string
  salePrice: string
  saleEndsOn: string
  stockQuantity: string // chỉ có khi thêm mới
  lowStockAt: string
  unit: string
  description: string
  imageUrl: string
}

const isLow = (p: Product) => p.sellableQuantity <= p.lowStockAt

/** UC-09 Tra cứu sản phẩm (mọi nhân viên) + UC-02 Thêm/Sửa/Xóa (Manager). */
export default function ProductsPage() {
  const isManager = useAuth().can('MANAGER')
  const feedback = useFeedback()
  const [keyword, setKeyword] = useState('')
  const [filter, setFilter] = useState({ q: '', categoryId: '' })
  const [editing, setEditing] = useState<Partial<Product> | null>(null) // null: đóng form, {}: thêm mới, product: sửa

  const categories = useApi<Category[]>('/categories')
  const products = useApi<Product[]>('/products' + qs(filter), { live: ['products'] })

  function search(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setFilter((f) => ({ ...f, q: keyword }))
    products.reload()
  }

  async function save(values: FormFields) {
    const isNew = !editing?.id
    const body = {
      categoryId: Number(values.categoryId),
      name: values.name.trim(),
      barcode: trimToNull(values.barcode),
      price: parseMoney(values.price),
      salePrice: values.salePrice.trim() ? parseMoney(values.salePrice) : null,
      saleEndsOn: trimToNull(values.saleEndsOn),
      stockQuantity: isNew ? Number(values.stockQuantity) : editing.stockQuantity,
      lowStockAt: Number(values.lowStockAt),
      unit: trimToNull(values.unit) ?? 'cái',
      description: trimToNull(values.description),
      imageUrl: values.imageUrl.trim(), // chuỗi rỗng = xóa ảnh, null = giữ ảnh cũ
      version: editing?.version ?? null,
    }
    const saved = isNew ? await api.post<Product>('/products', body) : await api.put<Product>(`/products/${editing.id}`, body)
    setEditing(isNew ? saved : null) // vừa thêm thì mở lại để thêm ảnh
    feedback.success(isNew ? `Đã thêm ${saved.name}. Bạn thêm ảnh luôn được.` : `Đã lưu sản phẩm: ${saved.name}`)
    products.reload()
  }

  async function remove(p: Product) {
    const ok = await feedback.confirm({
      title: 'Xóa sản phẩm',
      message: `Bạn có chắc muốn xóa sản phẩm "${p.name}"?`,
      action: 'Xóa sản phẩm',
    })
    if (!ok) return
    try {
      await api.delete(`/products/${p.id}`)
      feedback.success(`Đã xóa sản phẩm: ${p.name}`)
      products.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  const columns: Column<Product>[] = [
    { header: 'Tên sản phẩm', cell: (p) => <span className="strong">{p.name}</span> },
    { header: 'Danh mục', cell: (p) => p.categoryName },
    { header: 'Barcode', cell: (p) => p.barcode, nowrap: true },
    { header: 'Giá bán', cell: (p) => <Price of={p} />, numeric: true, nowrap: true },
    {
      header: 'Tồn kho',
      numeric: true,
      cell: (p) => (
        <>
          {isLow(p) && <span className="badge badge-warn">Sắp hết</span>}{' '}
          {number(p.stockQuantity)} {p.unit}
          {p.sellableQuantity < p.stockQuantity && (
            <div className="text-danger small">{number(p.stockQuantity - p.sellableQuantity)} đã hết hạn</div>
          )}
        </>
      ),
    },
  ]
  if (isManager) {
    columns.push({
      header: 'Thao tác',
      numeric: true,
      cell: (p) => <RowActions onEdit={() => setEditing(p)} onDelete={() => remove(p)} />,
    })
  }

  return (
    <>
      <PageHeader title="Sản phẩm">
        {isManager && (
          <button type="button" className="btn btn-primary" onClick={() => setEditing({})}>
            <Plus size={16} aria-hidden="true" />
            Thêm sản phẩm
          </button>
        )}
      </PageHeader>

      <form className="toolbar" onSubmit={search}>
        <input
          className="grow"
          type="search"
          aria-label="Tìm sản phẩm"
          placeholder="Tìm theo tên hoặc quét barcode..."
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
        <select
          aria-label="Lọc theo danh mục"
          value={filter.categoryId}
          onChange={(e) => setFilter({ q: keyword, categoryId: e.target.value })}
        >
          <option value="">Tất cả danh mục</option>
          {categories.data?.map((c) => (
            <option key={c.id} value={c.id}>
              {c.name}
            </option>
          ))}
        </select>
        <button type="submit" className="btn btn-primary">
          Tìm
        </button>
      </form>

      <LoadError of={categories} />
      <LoadError of={products} />
      <DataTable
        columns={columns}
        rows={products.data}
        loading={products.loading}
        empty="Không có sản phẩm"
        rowClass={(p) => (isLow(p) ? 'is-low' : '')}
      />

      {editing && (
        <FormDialog
          key={editing.id ?? 'new'}
          title={editing.id ? `Sửa sản phẩm #${editing.id}` : 'Thêm sản phẩm'}
          onSubmit={save}
          onClose={() => setEditing(null)}
        >
          <Field label="Tên sản phẩm *" wide>
            <input name="name" defaultValue={editing.name} required />
          </Field>
          <Field label="Danh mục *">
            <select name="categoryId" defaultValue={editing.categoryId ?? ''} required>
              <option value="" disabled>
                -- Chọn danh mục --
              </option>
              {categories.data?.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Barcode">
            <input name="barcode" defaultValue={editing.barcode ?? ''} />
          </Field>
          <Field label="Giá bán (đ) *">
            <MoneyInput name="price" defaultValue={editing.price} required />
          </Field>
          <Field label="Đơn vị">
            <input name="unit" defaultValue={editing.unit ?? 'cái'} />
          </Field>
          <Field label="Giá giảm (đ)" hint="Để trống là bán giá thường">
            <MoneyInput name="salePrice" defaultValue={editing.salePrice ?? ''} />
          </Field>
          <Field label="Giảm tới hết ngày" hint="Để trống là giảm tới khi bạn gỡ">
            <input name="saleEndsOn" type="date" defaultValue={editing.saleEndsOn ?? ''} />
          </Field>
          {editing.id ? (
            <Field label="Tồn kho" hint="Đổi tồn kho ở màn hình Kho hàng">
              <input value={editing.stockQuantity} readOnly />
            </Field>
          ) : (
            <Field label="Tồn kho ban đầu" hint="Để 0 rồi lập phiếu nhập nếu muốn ghi giá nhập và hạn dùng">
              <input name="stockQuantity" type="number" min="0" step="1" defaultValue="0" required />
            </Field>
          )}
          <Field label="Báo sắp hết khi còn">
            <input name="lowStockAt" type="number" min="0" step="1" defaultValue={editing.lowStockAt ?? 10} required />
          </Field>
          {editing.id ? (
            <ProductImages productId={editing.id} />
          ) : (
            <p className="field-wide muted small">Lưu sản phẩm xong thì thêm ảnh được ngay.</p>
          )}
          <Field label="Hoặc link ảnh" hint="Hiện sau các ảnh đã tải lên" wide>
            <input name="imageUrl" type="url" placeholder="https://..." defaultValue={editing.imageUrl ?? ''} />
          </Field>
          <Field label="Mô tả" wide>
            <input name="description" defaultValue={editing.description ?? ''} />
          </Field>
        </FormDialog>
      )}
    </>
  )
}
