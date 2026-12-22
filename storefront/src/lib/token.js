/** Mã theo dõi đơn: 192 bit ngẫu nhiên, 32 ký tự base64url. Ai có mã này thì xem được đơn. */
export function newTrackingToken() {
  const bytes = crypto.getRandomValues(new Uint8Array(24))
  return btoa(String.fromCharCode(...bytes)).replaceAll('+', '-').replaceAll('/', '_')
}
