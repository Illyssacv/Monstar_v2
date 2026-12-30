import { useEffect, useState } from 'react'
import { api, errorMessage, imageSrc } from '../api/client'
import type { PackingItem, PackingOrder } from '../api/types'
import { useApi } from '../api/useApi'
import { useFeedback } from '../components/FeedbackContext'
import { Badge, Card, LoadError, PageHeader } from '../components/ui'
import { dateTime, number } from '../lib/format'

const STORAGE_KEY = 'packing.picked'

/** Các món đã lấy, dạng "mã đơn:mã sản phẩm". Nhớ trên máy này tới khi đóng tab, để xem thư rồi quay lại không phải tích lại. */
function loadPicked(): ReadonlySet<string> {
  try {
    return new Set(JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? '[]') as string[])
  } catch {
    return new Set()
  }
}

/** Đơn online đã xác nhận: lấy đủ món, gói xong thì đánh dấu. Không có thông tin khách (Assistant+). */
export default function PackingPage() {
  const feedback = useFeedback()
  const orders = useApi<PackingOrder[]>('/packing', { live: ['orders'] })
  const [picked, setPicked] = useState(loadPicked)
  useEffect(() => sessionStorage.setItem(STORAGE_KEY, JSON.stringify([...picked])), [picked])
  const [busyId, setBusyId] = useState<number | null>(null)

  const waiting = orders.data?.filter((o) => !o.packedAt) ?? []
  const packed = orders.data?.filter((o) => o.packedAt) ?? []

  function toggle(key: string) {
    setPicked((old) => {
      const next = new Set(old)
      if (!next.delete(key)) next.add(key)
      return next
    })
  }

  async function mark(o: PackingOrder, done: boolean) {
    setBusyId(o.orderId)
    try {
      await (done ? api.put(`/packing/${o.orderId}`) : api.delete(`/packing/${o.orderId}`))
      feedback.success(done ? `Đã gói xong ${o.code}` : `Đơn ${o.code} quay lại danh sách cần gói`)
      setPicked((old) => new Set([...old].filter((key) => !key.startsWith(`${o.orderId}:`))))
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    setBusyId(null)
    orders.reload()
  }

  return (
    <>
      <PageHeader title="Đóng gói" />
      <LoadError of={orders} />

      <h2 className="section-title">Cần gói ({number(waiting.length)})</h2>
      {orders.data && waiting.length === 0 && <p className="empty">Không có đơn nào cần gói</p>}
      <div className="packing">
        {waiting.map((o) => {
          const left = o.items.filter((i) => !picked.has(`${o.orderId}:${i.productId}`)).length
          return (
            <Card key={o.orderId} title={o.code}>
              {o.confirmedAt && <p className="muted small">Xác nhận lúc {dateTime(o.confirmedAt)}</p>}
              <ul className="packing-items">
                {o.items.map((i) => {
                  const key = `${o.orderId}:${i.productId}`
                  return (
                    <li key={key}>
                      <label className="check">
                        <input type="checkbox" checked={picked.has(key)} onChange={() => toggle(key)} />
                        <ItemInfo item={i} />
                      </label>
                    </li>
                  )
                })}
              </ul>
              <button
                type="button"
                className="btn btn-primary"
                disabled={left > 0 || busyId === o.orderId}
                onClick={() => mark(o, true)}
              >
                {left > 0 ? `Còn ${number(left)} món chưa lấy` : 'Đã gói xong'}
              </button>
            </Card>
          )
        })}
      </div>

      {packed.length > 0 && (
        <>
          <h2 className="section-title">Đã gói, chờ giao ({number(packed.length)})</h2>
          <div className="packing">
            {packed.map((o) => (
              <Card key={o.orderId} title={o.code}>
                <div>
                  <Badge of={{ label: 'Đã gói', tone: 'ok' }} />{' '}
                  <span className="muted small">
                    {o.packedByName}, {dateTime(o.packedAt)}
                  </span>
                </div>
                <ul className="packing-items">
                  {o.items.map((i) => (
                    <li key={i.productId}>
                      <ItemInfo item={i} />
                    </li>
                  ))}
                </ul>
                <button type="button" className="btn btn-ghost" disabled={busyId === o.orderId} onClick={() => mark(o, false)}>
                  Gói lại
                </button>
              </Card>
            ))}
          </div>
        </>
      )}
    </>
  )
}

function ItemInfo({ item: i }: { item: PackingItem }) {
  return (
    <span className="packing-item">
      {i.imageUrl && <img src={imageSrc(i.imageUrl)} alt="" loading="lazy" />}
      <span>
        {i.name}
        {i.barcode && <span className="muted small packing-barcode">{i.barcode}</span>}
      </span>
      <b>
        {number(i.quantity)} {i.unit}
      </b>
    </span>
  )
}
