/**
 * columns: [{ header, cell: (row) => node, numeric?, nowrap? }]
 * `rows` = null nghĩa là chưa tải xong lần đầu.
 */
export function DataTable({ columns, rows, empty, loading, rowKey = (r) => r.id, rowClass, onRowClick }) {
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
                <td key={c.header} className={cellClass(c)}>
                  {c.cell(row)}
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

const cellClass = (c) => [c.numeric && 'num', c.nowrap && 'nowrap'].filter(Boolean).join(' ') || undefined
