import { useState } from 'react'
import { api, errorMessage } from '../lib/api'
import { money } from '../lib/format'
import { voucherDiscount } from '../lib/shop'
import type { Voucher } from '../lib/types'

interface Props {
  goods: number
  voucher: Voucher | null
  onChange: (voucher: Voucher | null) => void
}

/** Ô nhập mã khuyến mãi. Nằm trong form đặt hàng nên Enter ở đây là áp dụng mã, không phải gửi đơn. */
export function VoucherBox({ goods, voucher, onChange }: Props) {
  const [code, setCode] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function apply() {
    if (!code.trim() || busy) return
    setBusy(true)
    setError(null)
    try {
      onChange(await api.get<Voucher>(`/shop/voucher?code=${encodeURIComponent(code.trim())}`))
      setCode('')
    } catch (err) {
      setError(errorMessage(err))
    }
    setBusy(false)
  }

  if (voucher) {
    return (
      <div className="voucher">
        <p>
          <strong>{voucher.code}</strong>
          <small>
            {voucherDiscount(voucher, goods) > 0
              ? voucher.name
              : `Mua thêm ${money(voucher.minOrder - goods)} để dùng mã này`}
          </small>
        </p>
        <button type="button" className="text-btn" onClick={() => onChange(null)}>
          Bỏ mã
        </button>
      </div>
    )
  }

  return (
    <div>
      <div className="voucher-form">
        <input
          aria-label="Mã khuyến mãi"
          placeholder="Mã khuyến mãi"
          autoComplete="off"
          maxLength={30}
          value={code}
          onChange={(e) => setCode(e.target.value)}
          onKeyDown={(e) => {
            if (e.key !== 'Enter') return
            e.preventDefault()
            apply()
          }}
        />
        <button type="button" className="btn btn-quiet" disabled={busy || !code.trim()} onClick={apply}>
          Áp dụng
        </button>
      </div>
      {error && (
        <p className="voucher-error" role="alert">
          {error}
        </p>
      )}
    </div>
  )
}
