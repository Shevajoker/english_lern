export interface WsMessage {
  type: string
  [key: string]: unknown
}

export interface GameSocket {
  ws: WebSocket
  send: (message: Record<string, unknown>) => void
  close: () => void
  nowServer: () => number
}

const SYNC_INTERVAL_MS = 10_000

export function createGameSocket(
  token: string,
  code: string,
  handlers: {
    onMessage: (message: WsMessage) => void
    onOpen?: () => void
    onClose?: () => void
  },
): GameSocket {
  const proto = window.location.protocol === 'https:' ? 'wss' : 'ws'
  const url = `${proto}://${window.location.host}/ws?token=${encodeURIComponent(token)}&game=${encodeURIComponent(code)}`
  const ws = new WebSocket(url)
  let offsetMs = 0
  let syncTimer: number | undefined

  const send = (message: Record<string, unknown>) => {
    if (ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify(message))
    }
  }

  const nowServer = () => Date.now() + offsetMs

  const sendSync = () => send({ type: 'sync', t1: Date.now() })

  ws.onopen = () => {
    sendSync()
    syncTimer = window.setInterval(sendSync, SYNC_INTERVAL_MS)
    handlers.onOpen?.()
  }
  ws.onmessage = (event) => {
    let message: WsMessage
    try {
      message = JSON.parse(event.data) as WsMessage
    } catch {
      return
    }
    if (message.type === 'net:ping') {
      send({ type: 'net:pong', t1: message.t1 })
      return
    }
    if (message.type === 'sync') {
      const t1 = Number(message.t1)
      const t2 = Number(message.t2)
      const receivedAt = Date.now()
      if (Number.isFinite(t1) && Number.isFinite(t2)) {
        const rtt = receivedAt - t1
        offsetMs = t2 + rtt / 2 - receivedAt
      }
      return
    }
    handlers.onMessage(message)
  }
  ws.onclose = () => {
    if (syncTimer !== undefined) {
      window.clearInterval(syncTimer)
    }
    handlers.onClose?.()
  }
  return {
    ws,
    send,
    close: () => ws.close(),
    nowServer,
  }
}