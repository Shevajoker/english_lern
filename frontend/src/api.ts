import { getPlayer, notifyLogout } from './auth'

export class ApiError extends Error {
  code: string
  status: number

  constructor(code: string, status: number, message: string) {
    super(message)
    this.code = code
    this.status = status
  }
}

export interface ListSummary {
  id: string
  name: string
  wordCount: number
  createdAt: string
}

export interface WordView {
  id: string
  en: string
  ru: string
}

export interface ListDetail {
  id: string
  name: string
  createdAt: string
  words: WordView[]
}

export interface SkippedLine {
  line: number
  text: string
  reason: string
}

export interface BulkResponse {
  added: number
  total: number
  skipped: SkippedLine[]
}

export interface GameCreateResponse {
  code: string
  joinUrl: string
  maxPlayers: number
}

export interface PlayerSlot {
  id: string
  nickname: string
  role: string
  connected?: boolean
}

export interface GameView {
  code: string
  status: string
  rounds: number
  targetCount: number
  penaltyEnabled: boolean
  players: PlayerSlot[]
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  body?: unknown
}

export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = { 'Content-Type': 'application/json' }
  const player = getPlayer()
  if (player) {
    headers['Authorization'] = `Bearer ${player.token}`
  }
  const response = await fetch(`/api${path}`, {
    method: options.method ?? 'GET',
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  })
  if (response.status === 204) {
    return undefined as T
  }
  const text = await response.text()
  let data: unknown = null
  if (text) {
    try {
      data = JSON.parse(text)
    } catch {
      data = null
    }
  }
  if (!response.ok) {
    const err = data as { code?: string; message?: string } | null
    if (response.status === 401) {
      notifyLogout()
    }
    throw new ApiError(err?.code ?? 'error', response.status, err?.message ?? `HTTP ${response.status}`)
  }
  return data as T
}