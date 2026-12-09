import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  LEGACY_STARTUP_REMINDER_KEY,
  REMINDER_PREF_KEYS,
  readReminderPreferences,
  writeReminderPreference
} from './reminderPreferences'

describe('reminder preferences', () => {
  let store

  beforeEach(() => {
    store = new Map()
    vi.stubGlobal('localStorage', {
      getItem: (key) => (store.has(key) ? store.get(key) : null),
      setItem: (key, value) => store.set(key, String(value)),
      removeItem: (key) => store.delete(key)
    })
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('defaults to bill disabled, annual and expiry enabled', () => {
    expect(readReminderPreferences()).toEqual({
      bill: false,
      annual: true,
      expiry: true
    })
  })

  it('respects legacy disabled popup preference until new keys are set', () => {
    store.set(LEGACY_STARTUP_REMINDER_KEY, 'false')
    expect(readReminderPreferences()).toEqual({
      bill: false,
      annual: false,
      expiry: false
    })

    writeReminderPreference('bill', true)
    expect(store.get(REMINDER_PREF_KEYS.bill)).toBe('true')
    expect(readReminderPreferences()).toEqual({
      bill: true,
      annual: true,
      expiry: true
    })
  })

  it('stores three independent toggles', () => {
    writeReminderPreference('bill', true)
    writeReminderPreference('annual', false)
    writeReminderPreference('expiry', false)
    expect(readReminderPreferences()).toEqual({
      bill: true,
      annual: false,
      expiry: false
    })
  })
})
