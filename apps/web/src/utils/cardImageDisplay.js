const SAFE_IMAGE_MIME = /^image\/(?!svg)[a-z0-9.+-]+$/i
const SAFE_DATA_IMAGE_URL = /^data:(image\/[a-z0-9.+-]+);base64,([a-z0-9+/=\s]+)$/i
const URI_SCHEME_PREFIX = /^[a-z][a-z0-9+.-]*:/i
const RAW_BASE64_PATTERN = /^[a-z0-9+/]+={0,2}$/i

export function resolveCardImageSrc(image) {
  const raw = String(typeof image === 'string' ? image : image?.data || '').trim()
  if (!raw) return ''

  if (/^data:/i.test(raw)) {
    const match = raw.match(SAFE_DATA_IMAGE_URL)
    if (!match) return ''
    const mime = match[1].toLowerCase()
    if (!SAFE_IMAGE_MIME.test(mime)) return ''
    const payload = match[2].replace(/\s+/g, '')
    if (!payload || !RAW_BASE64_PATTERN.test(payload)) return ''
    return `data:${mime};base64,${payload}`
  }

  if (URI_SCHEME_PREFIX.test(raw)) {
    return ''
  }

  const compact = raw.replace(/\s+/g, '')
  if (!compact || !RAW_BASE64_PATTERN.test(compact)) {
    return ''
  }

  const explicitMime = typeof image === 'object' ? String(image?.mimeType || '').trim().toLowerCase() : ''
  if (explicitMime && !SAFE_IMAGE_MIME.test(explicitMime)) {
    return ''
  }
  const mime = explicitMime || 'image/jpeg'
  return `data:${mime};base64,${compact}`
}

export function cardImageLabel(image) {
  const name = typeof image === 'object' ? String(image?.name || '').trim() : ''
  return name || '卡片照片'
}
