const numberFmt = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 })
const dateTimeFmt = new Intl.DateTimeFormat('vi-VN', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

export const money = (n) => `${numberFmt.format(n ?? 0)} ₫`
export const dateTime = (iso) => dateTimeFmt.format(new Date(iso))

/** Bỏ dấu để gõ "meo" vẫn tìm ra "mèo" */
export const fold = (s) =>
  (s ?? '')
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .replace(/đ/gi, 'd')
    .toLowerCase()
