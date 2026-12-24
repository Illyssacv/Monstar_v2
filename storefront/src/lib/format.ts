const numberFmt = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 })
const dateTimeFmt = new Intl.DateTimeFormat('vi-VN', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

export const money = (n: number) => `${numberFmt.format(n)} ₫`
export const dateTime = (iso: string) => dateTimeFmt.format(new Date(iso))

/** Bỏ dấu để gõ "meo" vẫn tìm ra "mèo" */
export const fold = (s: string) =>
  s
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .replace(/đ/gi, 'd')
    .toLowerCase()
