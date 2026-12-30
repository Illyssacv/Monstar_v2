import { useState, type ChangeEvent } from 'react'
import { ImagePlus, Star, Trash2 } from 'lucide-react'
import { api, errorMessage, imageSrc } from '../api/client'
import { useApi } from '../api/useApi'
import { shrinkImage } from '../lib/image'
import { LoadError } from './ui'

const MAX = 6 // khớp ProductImageService.MAX_IMAGES

/** Ảnh tải lên của một sản phẩm. Thêm, xóa, đổi ảnh chính có tác dụng ngay, không đợi bấm Lưu. */
export function ProductImages({ productId }: { productId: number }) {
  const path = `/products/${productId}/images`
  const images = useApi<number[]>(path)
  const [changed, setChanged] = useState<number[] | null>(null)
  const [busy, setBusy] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const ids = changed ?? images.data ?? []

  async function run(label: string, work: () => Promise<void>) {
    setBusy(label)
    setError(null)
    try {
      await work()
    } catch (err) {
      setError(errorMessage(err))
    }
    setBusy(null)
  }

  function upload(e: ChangeEvent<HTMLInputElement>) {
    const files = [...(e.target.files ?? [])]
    e.target.value = '' // chọn lại đúng file đó vẫn được
    run('Đang tải ảnh lên...', async () => {
      for (const file of files) setChanged(await api.post<number[]>(path, await shrinkImage(file)))
    })
  }
  const remove = (id: number) => run('Đang xóa...', async () => setChanged(await api.delete<number[]>(`${path}/${id}`)))
  const makeMain = (id: number) =>
    run('Đang lưu...', async () => setChanged(await api.put<number[]>(path, [id, ...ids.filter((x) => x !== id)])))

  return (
    <div className="field field-wide">
      <span>Ảnh trên web khách</span>
      <LoadError of={images} />
      <div className="product-images">
        {ids.map((id, i) => (
          <figure key={id}>
            <img src={imageSrc(`/api/shop/images/${id}`)} alt={`Ảnh ${i + 1}`} />
            <figcaption>
              {i === 0 ? (
                <span className="badge badge-ok">Ảnh chính</span>
              ) : (
                <button type="button" className="icon-btn" aria-label={`Đặt ảnh ${i + 1} làm ảnh chính`} title="Đặt làm ảnh chính" disabled={busy !== null} onClick={() => makeMain(id)}>
                  <Star size={16} />
                </button>
              )}
              <button type="button" className="icon-btn" aria-label={`Xóa ảnh ${i + 1}`} title="Xóa ảnh" disabled={busy !== null} onClick={() => remove(id)}>
                <Trash2 size={16} />
              </button>
            </figcaption>
          </figure>
        ))}
        {ids.length < MAX && (
          <label className="add-image">
            <input type="file" accept="image/*" multiple disabled={busy !== null || !images.data} onChange={upload} />
            <ImagePlus size={22} aria-hidden="true" />
            Thêm ảnh
          </label>
        )}
      </div>
      <small className={error ? 'text-danger' : 'muted'} role="status">
        {error ?? busy ?? `Tối đa ${MAX} ảnh, có tác dụng ngay. Chưa có ảnh thì web khách hiện hình minh họa.`}
      </small>
    </div>
  )
}
