const MAX_SIDE = 1600

/** Thu nhỏ ảnh ngay trên máy thành JPEG, để ảnh điện thoại vài MB tải lên nhanh. Nhận mọi định dạng trình duyệt đọc được. */
export async function shrinkImage(file: File): Promise<Blob> {
  const bitmap = await createImageBitmap(file).catch(() => null)
  if (!bitmap) throw new Error(`Không đọc được ảnh "${file.name}". Hãy dùng ảnh JPEG, PNG hoặc WebP.`)
  const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height))
  const canvas = document.createElement('canvas')
  canvas.width = Math.max(1, Math.round(bitmap.width * scale))
  canvas.height = Math.max(1, Math.round(bitmap.height * scale))
  const context = canvas.getContext('2d')
  if (!context) throw new Error('Trình duyệt này không xử lý được ảnh')
  context.fillStyle = '#fff' // JPEG không có nền trong suốt
  context.fillRect(0, 0, canvas.width, canvas.height)
  context.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
  bitmap.close()
  return new Promise((resolve, reject) =>
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('Không xử lý được ảnh'))), 'image/jpeg', 0.9),
  )
}
