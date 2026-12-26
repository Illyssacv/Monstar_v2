import { useState, type SubmitEvent } from 'react'
import { api, errorMessage } from '../api/client'
import type { CashShift } from '../api/types'
import { useApi } from '../api/useApi'
import { useAuth } from '../auth/AuthContext'
import { DataTable, type Column } from '../components/DataTable'
import { FormDialog } from '../components/Dialog'
import { useFeedback } from '../components/FeedbackContext'
import { Card, Field, LoadError, MoneyInput, PageHeader } from '../components/ui'
import { formValues } from '../lib/form'
import { dateTime, money, parseMoney, trimToNull } from '../lib/format'

/** Mở ca, chốt ca và đối chiếu tiền mặt trong ngăn (Cashier+). */
export default function CashShiftPage() {
  const { user, can } = useAuth()
  const feedback = useFeedback()
  const isManager = can('MANAGER')
  const current = useApi<CashShift | null>('/cash-shifts/current', { live: ['orders'] })
  const history = useApi<CashShift[]>('/cash-shifts', { live: ['orders'] })
  const [closing, setClosing] = useState<CashShift | null>(null)
  const [busy, setBusy] = useState(false)
  const shift = current.data

  function reload() {
    current.reload()
    history.reload()
  }

  async function open(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const { openingCash } = formValues<{ openingCash: string }>(e.currentTarget)
    setBusy(true)
    try {
      await api.post('/cash-shifts', { openingCash: parseMoney(openingCash) })
      feedback.success('Đã mở ca thu ngân')
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    setBusy(false)
    reload()
  }

  const columns: Column<CashShift>[] = [
    { header: 'Nhân viên', cell: (s) => <span className="strong">{s.employeeName}</span> },
    { header: 'Mở ca', cell: (s) => dateTime(s.openedAt), nowrap: true },
    { header: 'Chốt ca', cell: (s) => (s.closedAt ? dateTime(s.closedAt) : 'Đang mở'), nowrap: true },
    { header: 'Đầu ca', cell: (s) => money(s.openingCash), numeric: true },
    { header: 'Phải có', cell: (s) => money(s.expectedCash), numeric: true },
    { header: 'Đếm được', cell: (s) => (s.countedCash === null ? '—' : money(s.countedCash)), numeric: true },
    { header: 'Chênh lệch', cell: (s) => (s.difference === null ? '—' : <Difference amount={s.difference} />), numeric: true },
    {
      header: 'Ghi chú',
      cell: (s) => (
        <>
          {s.note}
          {s.closedByName && s.closedByName !== s.employeeName && (
            <div className="muted small">{s.closedByName} chốt giúp</div>
          )}
        </>
      ),
    },
  ]
  if (isManager) {
    columns.push({
      header: 'Thao tác',
      numeric: true,
      cell: (s) =>
        !s.closedAt &&
        s.employeeId !== user?.employeeId && (
          <button type="button" className="btn btn-ghost btn-small" onClick={() => setClosing(s)}>
            Chốt giúp
          </button>
        ),
    })
  }

  return (
    <>
      <PageHeader title="Ca thu ngân" />
      <LoadError of={current} />
      {shift && (
        <Card title={`Ca của bạn, mở lúc ${dateTime(shift.openedAt)}`}>
          <dl className="totals">
            <dt>Tiền đầu ca</dt>
            <dd>{money(shift.openingCash)}</dd>
            <dt>Thu tiền mặt</dt>
            <dd>{money(shift.cashIn)}</dd>
            <dt>Hoàn tiền mặt</dt>
            <dd>{shift.cashOut > 0 ? `-${money(shift.cashOut)}` : money(0)}</dd>
            <dt className="total-big">Phải có trong ngăn</dt>
            <dd className="total-big">{money(shift.expectedCash)}</dd>
          </dl>
          <div>
            <button type="button" className="btn btn-primary" onClick={() => setClosing(shift)}>
              Chốt ca
            </button>
          </div>
        </Card>
      )}
      {!shift && !current.loading && !current.error && (
        <Card title="Bạn chưa mở ca">
          <p className="muted">Đếm tiền lẻ đang có trong ngăn rồi mở ca. Từ lúc đó, tiền mặt bạn thu sẽ được cộng vào ca này.</p>
          <form className="toolbar" onSubmit={open}>
            <label className="inline-field">
              Tiền đầu ca (₫) <MoneyInput name="openingCash" defaultValue="0" required />
            </label>
            <button type="submit" className="btn btn-primary" disabled={busy}>
              Mở ca
            </button>
          </form>
        </Card>
      )}

      <h2 className="section-title">{isManager ? 'Các ca trong 30 ngày qua' : 'Ca của bạn trong 30 ngày qua'}</h2>
      <LoadError of={history} />
      <DataTable rows={history.data} columns={columns} loading={history.loading} empty="Chưa có ca nào" />

      {closing && (
        <CloseShiftDialog
          // Hóa đơn mới trong lúc đang đếm tiền thì số phải có cũng đổi theo
          shift={history.data?.find((s) => s.id === closing.id) ?? closing}
          onClose={() => setClosing(null)}
          onDone={(closed) => {
            setClosing(null)
            feedback.success(`Đã chốt ca của ${closed.employeeName}: ${differenceText(closed.difference ?? 0)}`)
            reload()
          }}
        />
      )}
    </>
  )
}

interface CloseShiftProps {
  shift: CashShift
  onDone: (closed: CashShift) => void
  onClose: () => void
}

function CloseShiftDialog({ shift, onDone, onClose }: CloseShiftProps) {
  const [counted, setCounted] = useState('')
  const difference = parseMoney(counted) - shift.expectedCash // NaN khi chưa nhập xong

  async function submit(values: { note: string }) {
    onDone(
      await api.post<CashShift>(`/cash-shifts/${shift.id}/close`, {
        countedCash: parseMoney(counted),
        note: trimToNull(values.note),
      }),
    )
  }

  return (
    <FormDialog title={`Chốt ca của ${shift.employeeName}`} submitLabel="Chốt ca" onSubmit={submit} onClose={onClose}>
      <Field label="Tiền mặt đếm được trong ngăn (₫) *" wide>
        <MoneyInput value={counted} onChange={(e) => setCounted(e.target.value)} required />
      </Field>
      <Field label="Ghi chú" hint="Lý do chênh lệch, tiền đã lấy ra khỏi ngăn..." wide>
        <input name="note" maxLength={200} />
      </Field>
      <dl className="totals field-wide">
        <dt>Phải có</dt>
        <dd>{money(shift.expectedCash)}</dd>
        <dt className="total-big">Chênh lệch</dt>
        <dd className="total-big">{Number.isNaN(difference) ? '—' : <Difference amount={difference} />}</dd>
      </dl>
    </FormDialog>
  )
}

const differenceText = (amount: number) =>
  amount === 0 ? 'khớp' : `${amount > 0 ? 'thừa' : 'thiếu'} ${money(Math.abs(amount))}`

function Difference({ amount }: { amount: number }) {
  return <span className={amount === 0 ? 'text-ok' : 'text-danger'}>{differenceText(amount)}</span>
}
