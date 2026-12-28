import type { Key, ReactNode } from 'react'

export interface Column<T> {
  header: string
  cell: (row: T) => ReactNode
  numeric?: boolean
  nowrap?: boolean
}

interface Props<T> {
  columns: Column<T>[]
  /** null nghĩa là chưa tải xong lần đầu. */
  rows: T[] | null
  empty?: string
  loading?: boolean
  rowKey: (row: T) => Key
  rowClass?: (row: T) => string
  onRowClick?: (row: T) => void
}

/** Bảng của dữ liệu có `id`. Dữ liệu khác thì dùng `KeyedTable` và tự cho biết khóa của mỗi dòng. */
export function DataTable<T extends { id: Key }>(props: Omit<Props<T>, 'rowKey'>) {
  return <KeyedTable {...props} rowKey={(row) => row.id} />
}

/** Trên điện thoại mỗi dòng thành một thẻ: cột đầu là tiêu đề, các cột sau hiện kèm `data-label`. */
export function KeyedTable<T>({ columns, rows, empty, loading, rowKey, rowClass, onRowClick }: Props<T>) {
  return (
    <div className="table-wrap" aria-busy={loading || undefined}>
      <table className="table">
        <thead>
          <tr>
            {columns.map((c) => (
              <th key={c.header} scope="col" className={cellClass(c)}>
                {c.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows?.map((row) => (
            <tr
              key={rowKey(row)}
              className={`${rowClass?.(row) ?? ''} ${onRowClick ? 'is-clickable' : ''}`}
              onClick={onRowClick && (() => onRowClick(row))}
            >
              {columns.map((c) => (
                <td key={c.header} className={cellClass(c)} data-label={c.header}>
                  <div className="cell">{c.cell(row)}</div>
                </td>
              ))}
            </tr>
          ))}
          {!rows?.length && (
            <tr>
              <td className="table-empty" colSpan={columns.length}>
                {loading ? 'Đang tải...' : empty}
              </td>
            </tr>
          )}
        </tbody>
      </table>
    </div>
  )
}

const cellClass = (c: { numeric?: boolean; nowrap?: boolean }) => [c.numeric && 'num', c.nowrap && 'nowrap'].filter(Boolean).join(' ') || undefined
