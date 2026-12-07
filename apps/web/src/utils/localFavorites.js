export const FAVORITES_KEY = 'walletLocalFavoritesV1'
export const readFavoriteIDs = value => new Set(Array.isArray(value) ? value.filter(id => typeof id === 'string' && id) : [])
