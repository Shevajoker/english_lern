export interface WsMessage {
  type: string
  [key: string]: unknown
}

export interface GameSocket {
  ws: WebSocket
  send: (message: Record<string, unknown>) => void
  close: () => void
}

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
  const send = (message: Record<string, unknown>) => {
    if (ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify(message))
    }
  }
  ws.onopen = () => {
    send({ type: 'sync', t1: Date.now() })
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
    handlers.onMessage(message)
  }
  ws.onclose = () => handlers.onClose?.()
  return {
    ws,
    send,
    close: () => ws.close(),
  }
}