import { describe, expect, it } from 'vitest'
import { cardImageLabel, resolveCardImageSrc } from './cardImageDisplay'

describe('cardImageDisplay', () => {
  it('supports valid data URLs and raw Base64 images with safe mime types', () => {
    expect(resolveCardImageSrc('data:image/png;base64,iVBORw0KGgo=')).toBe('data:image/png;base64,iVBORw0KGgo=')
    expect(resolveCardImageSrc({ data: 'iVBORw0KGgo=', mimeType: 'image/webp' })).toBe('data:image/webp;base64,iVBORw0KGgo=')
    expect(resolveCardImageSrc({ data: '  /9j/4AAQ==  ' })).toBe('data:image/jpeg;base64,/9j/4AAQ==')
  })

  it('rejects remote URLs, javascript schemes, SVG payloads, and invalid Base64', () => {
    expect(resolveCardImageSrc('https://example.com/card.png')).toBe('')
    expect(resolveCardImageSrc('http://example.com/card.png')).toBe('')
    expect(resolveCardImageSrc('javascript:alert(1)')).toBe('')
    expect(resolveCardImageSrc('data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=')).toBe('')
    expect(resolveCardImageSrc({ data: 'PHN2Zz48L3N2Zz4=', mimeType: 'image/svg+xml' })).toBe('')
    expect(resolveCardImageSrc('not valid base64 !!!')).toBe('')
  })

  it('formats friendly user-facing labels without exposing internal source keys', () => {
    expect(cardImageLabel({ name: '卡片正面', source: 'web_upload' })).toBe('卡片正面')
    expect(cardImageLabel({ source: 'web_upload' })).toBe('卡片照片')
    expect(cardImageLabel({ source: 'legacy' })).toBe('卡片照片')
    expect(cardImageLabel('raw-string')).toBe('卡片照片')
  })
})
