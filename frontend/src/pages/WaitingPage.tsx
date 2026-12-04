import { useCallback, useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { type PlayerSlot } from '../api'
import type { Player } from '../auth'
import { createGameSocket, type GameSocket, type WsMessage } from '../ws'
import DuelScreen from './DuelScreen'

export interface GameSettings {
  rounds: number
  targetCount: number
  penaltyEnabled: boolean
}

type Phase = 'connecting' | 'waiting' | 'starting' | 'closed'

export default function WaitingPage({ player }: { player: Player }) {
  const { code } = useParams<{ code: string }>()
  const normalized = (code ?? '').toUpperCase()
  const [phase, setPhase] = useState<Phase>('connecting')
  const [players, setPlayers] = useState<PlayerSlot[]>([])
  const [maxPlayers, setMaxPlayers] = useState(2)
  const [settings, setSettings] = useState<GameSettings | null>(null)
  const [socket, setSocket] = useState<GameSocket | null>(null)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)
  const [connected, setConnected] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const listenersRef = useRef(new Set<(message: WsMessage) => void>())
  const bufferRef = useRef<WsMessage[]>([])
  const startedRef = useRef(false)

  const subscribe = useCallback((handler: (message: WsMessage) => void) => {
    listenersRef.current.add(handler)
    const buffered = bufferRef.current
    bufferRef.current = []
    buffered.forEach((message) => handler(message))
    return () => {
      listenersRef.current.delete(handler)
    }
  }, [])

  useEffect(() => {
    let cancelled = false
    startedRef.current = false
    bufferRef.current = []
    const gameSocket = createGameSocket(player.token, normalized, {
      onOpen: () => {
        setConnected(true)
        setPhase((current) => (current === 'starting' ? current : 'waiting'))
      },
      onMessage: (message: WsMessage) => {
        if (cancelled) return
        if (startedRef.current) {
          if (listenersRef.current.size > 0) {
            listenersRef.current.forEach((handler) => handler(message))
          } else {
            bufferRef.current.push(message)
          }
          return
        }
        if (message.type === 'lobby:joined') {
          setPlayers((message.players as PlayerSlot[]) ?? [])
          setMaxPlayers(Number(message.maxPlayers) || 2)
          setPhase('waiting')
        } else if (message.type === 'game:start') {
          startedRef.current = true
          setSettings(message.settings as GameSettings)
          setPhase('starting')
        } else if (message.type === 'error') {
          setErrorMessage(String(message.message ?? message.code ?? 'Ошибка'))
        }
      },
      onClose: () => {
        if (cancelled) return
        setConnected(false)
        setPhase((current) => (current === 'starting' ? current : 'closed'))
      },
    })
    setSocket(gameSocket)
    return () => {
      cancelled = true
      gameSocket.close()
    }
  }, [player.token, normalized, attempt])

  const connectedCount = players.filter((slot) => slot.connected === true).length
  const iAmHost = players.some((slot) => slot.id === player.id && slot.role === 'HOST')
  const everyoneReady = players.length >= maxPlayers && connectedCount >= maxPlayers
  const canStartEarly =
    phase === 'waiting' && iAmHost && players.length >= 2 && !everyoneReady && socket != null

  const inviteLink = `${window.location.origin}/join/${normalized}`

  const copyLink = async () => {
    try {
      await navigator.clipboard.writeText(inviteLink)
    } catch {
      window.prompt('Ссылка приглашения:', inviteLink)
    }
  }

  if (phase === 'starting' && settings) {
    return (
      <DuelScreen
        socket={socket}
        settings={settings}
        player={player}
        opponents={players}
        subscribe={subscribe}
        connected={connected}
      />
    )
  }

  return (
    <div className="stack">
      <h2 className="heading center">Ждём второго ковбоя</h2>

      <div className="card center-card">
        <span className="label">Код приглашения</span>
        <div className="code pulsing">{normalized}</div>
        <button className="btn" onClick={() => void copyLink()}>
          📋 Скопировать ссылку
        </button>
        <p className="muted small">{inviteLink}</p>
      </div>

      <div className="card">
        <span className="label">В салуне — {connectedCount} из {maxPlayers} подключились</span>
        {players.length === 0 && <p className="muted">Подключаемся…</p>}
        {players.map((slot) => (
          <div className="player-line" key={slot.id}>
            <span>
              {slot.nickname}
              {slot.id === player.id ? ' (это ты)' : ''}
              {slot.connected !== true && <span className="muted small"> · не подключён</span>}
            </span>
            <span className={`badge ${slot.role === 'HOST' ? 'badge-host' : ''}`}>
              {slot.role === 'HOST' ? 'хозяин' : 'гость'}
            </span>
          </div>
        ))}
        {phase === 'waiting' && players.length < 2 && (
          <p className="hint blink">Ждём соперника… отправь ему код.</p>
        )}
        {phase === 'waiting' && players.length >= 2 && players.length < maxPlayers && (
          <p className="hint">
            Подключилось {players.length} из {maxPlayers} — можно ждать остальных или начинать.
          </p>
        )}
        {phase === 'waiting' && everyoneReady && (
          <p className="ok">Все на месте — выходим на линию!</p>
        )}
        {canStartEarly && (
          <button
            className="btn btn-primary"
            onClick={() => socket?.send({ type: 'start' })}
          >
            ▶ Начать досрочно
          </button>
        )}
      </div>

      {phase === 'connecting' && <p className="muted center">Соединяемся…</p>}

      {phase === 'closed' && (
        <div className="card center-card">
          <p className="error">Связь оборвалась.</p>
          <button
            className="btn btn-primary"
            onClick={() => {
              setErrorMessage(null)
              setPhase('connecting')
              setAttempt((value) => value + 1)
            }}
          >
            Подключиться снова
          </button>
        </div>
      )}

      {errorMessage && <p className="error">{errorMessage}</p>}
    </div>
  )
}