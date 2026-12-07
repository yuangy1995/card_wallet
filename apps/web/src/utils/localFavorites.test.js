// @vitest-environment node
import { describe, it, expect } from 'vitest'
import { readFavoriteIDs } from './localFavorites'
describe('legacy local favorite ID reader', () => {
  it('deduplicates IDs and never keeps empty/malformed entries', () => {
    expect(Array.from(readFavoriteIDs(['a', 'b', 'b', '', null, 4]))).toEqual(['a','b'])
    expect(Array.from(readFavoriteIDs({one: true}))).toEqual([])
  })
})
