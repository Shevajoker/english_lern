export interface Player {
  id: string
  nickname: string
  token: string
}

const DEVICE_KEY = 'wd.deviceId'
const PLAYER_KEY = 'wd.player'

export function getDeviceId(): string | null {
  return localStorage.getItem(DEVICE_KEY)
}

export function setDeviceId(id: string): void {
  localStorage.setItem(DEVICE_KEY, id)
}

export function getPlayer(): Player | null {
  const raw = localStorage.getItem(PLAYER_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw) as Player
  } catch {
    return null
  }
}

export function setPlayer(player: Player): void {
  localStorage.setItem(PLAYER_KEY, JSON.stringify(player))
}

export function clearPlayer(): void {
  localStorage.removeItem(PLAYER_KEY)
}

export const LOGOUT_EVENT = 'wd:logout'

export function notifyLogout(): void {
  clearPlayer()
  window.dispatchEvent(new Event(LOGOUT_EVENT))
}