import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import type { PlayerSlot } from '../api'
import type { Player } from '../auth'
import type { GameSocket, WsMessage } from '../ws'
import type { GameSettings } from './WaitingPage'

const ANNOUNCE_MS = 800
const FIGHT_MS = 15_000

interface Target {
  id: number
  text: string
}

interface PrepareMsg {
  round: number
  total: number
  serverTime: number
  revealIn: number
  targets: Target[]
}

interface ResultMsg {
  round: number
  correctTargetId: number
  winnerId: string | null
  reactionMs: number | null
  score: Record<string, number>
}

interface Standing {
  playerId: string
  nickname: string
  score: number
  reactionMsSum: number
}

interface OverMsg {
  winnerId: string | null
  stats: {
    avgReactionMs: number | null
    misses: { round: number; word: string }[]
  }
  reviewWords: { en: string; ru: string }[]
  standings?: Standing[]
}

type Screen = 'aim' | 'resolve' | 'over'

export default function DuelScreen({
  socket,
  settings,
  player,
  opponents,
  subscribe,
  connected,
}: {
  socket: GameSocket | null
  settings: GameSettings
  player: Player
  opponents: PlayerSlot[]
  subscribe: (handler: (message: WsMessage) => void) => () => void
  connected: boolean
}) {
  const navigate = useNavigate()
  const [, setTick] = useState(0)
  const [screen, setScreen] = useState<Screen>('aim')
  const [prepare, setPrepare] = useState<PrepareMsg | null>(null)
  const [word, setWord] = useState<string | null>(null)
  const [result, setResult] = useState<ResultMsg | null>(null)
  const [over, setOver] = useState<OverMsg | null>(null)
  const [score, setScore] = useState<Record<string, number>>({})
  const [penalties, setPenalties] = useState<Record<string, number>>({})
  const [lastShotId, setLastShotId] = useState<number | null>(null)
  const [shaking, setShaking] = useState(false)

  useEffect(() => {
    const interval = window.setInterval(() => setTick((value) => value + 1), 100)
    return () => window.clearInterval(interval)
  }, [])

  useEffect(() => {
    const off = subscribe((message: WsMessage) => {
      if (message.type === 'round:prepare') {
        setPrepare(message as unknown as PrepareMsg)
        setWord(null)
        setResult(null)
        setScreen('aim')
        setPenalties({})
        setLastShotId(null)
      } else if (message.type === 'round:reveal') {
        setWord(String(message.word))
      } else if (message.type === 'penalty') {
        const playerId = String(message.playerId)
        const until = Number(message.until)
        setPenalties((current) => ({ ...current, [playerId]: until }))
        if (playerId === player.id) {
          setShaking(true)
          window.setTimeout(() => setShaking(false), 350)
        }
      } else if (message.type === 'round:result') {
        setResult(message as unknown as ResultMsg)
        setScore((message as unknown as ResultMsg).score)
        setScreen('resolve')
      } else if (message.type === 'game:over') {
        setOver(message as unknown as OverMsg)
        setScreen('over')
      }
    })
    return off
  }, [subscribe, player.id])

  if (!socket) {
    return <p className="muted center">Соединяемся…</p>
  }

  const now = socket.nowServer()
  const revealAt = prepare ? prepare.serverTime + ANNOUNCE_MS + prepare.revealIn : 0
  const fightEnd = revealAt + FIGHT_MS
  const inCooldown = now < (penalties[player.id] ?? 0)
  const cooldownLeft = inCooldown ? (penalties[player.id] ?? 0) - now : 0

  const shoot = (targetId: number) => {
    if (!prepare || word === null || screen !== 'aim' || inCooldown) return
    setLastShotId(targetId)
    socket.send({ type: 'shoot', round: prepare.round, targetId })
  }

  const others = opponents.filter((slot) => slot.id !== player.id)
  const nicknameOf = (id: string): string =>
    opponents.find((slot) => slot.id === id)?.nickname ?? 'Соперник'
  const isPenalized = (id: string): boolean => now < (penalties[id] ?? 0)

  if (screen === 'over' && over) {
    const iWon = over.winnerId === player.id
    const draw = over.winnerId === null
    const standings = over.standings ?? []
    const heading = iWon
      ? '🏆 Ты выиграл бой!'
      : draw
        ? '🤝 Ничья'
        : `💀 ${nicknameOf(over.winnerId ?? '')} выиграл(а)`
    return (
      <div className="stack">
        <h2 className={`heading center ${iWon ? 'ok' : draw ? '' : 'error'}`}>{heading}</h2>

        <div className="card">
          <span className="label">Итоговые места</span>
          {standings.length > 0 ? (
            standings.map((standing, index) => (
              <div className="review-row" key={standing.playerId}>
                <span>
                  {index + 1}.{' '}
                  <strong className={standing.playerId === player.id ? 'ok' : ''}>
                    {standing.nickname}
                    {standing.playerId === player.id ? ' (это ты)' : ''}
                  </strong>
                </span>
                <span className="muted">
                  {standing.score} очк. · {standing.reactionMsSum} мс
                </span>
              </div>
            ))
          ) : (
            <div className="scoreboard">
              {opponents.map((slot) => (
                <div className="score-card" key={slot.id}>
                  <span className="muted small">{slot.nickname}</span>
                  <strong>{score[slot.id] ?? 0}</strong>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="card">
          {over.stats.avgReactionMs !== null && (
            <p className="muted center">
              Средняя реакция победителя: <strong>{over.stats.avgReactionMs} мс</strong>
            </p>
          )}
          {over.stats.misses.length > 0 && (
            <>
              <span className="label">Промахи</span>
              <p className="muted">
                {over.stats.misses.map((miss) => `раунд ${miss.round} — ${miss.word}`).join(', ')}
              </p>
            </>
          )}
          {over.reviewWords.length > 0 && (
            <>
              <span className="label">Слова на повтор</span>
              <div className="review">
                {over.reviewWords.map((item) => (
                  <div className="review-row" key={item.en}>
                    <strong>{item.en}</strong>
                    <span className="muted">{item.ru}</span>
                  </div>
                ))}
              </div>
            </>
          )}
        </div>

        <button className="btn btn-primary" onClick={() => navigate('/create')}>
          🎯 Новая дуэль
        </button>
        <button className="btn" onClick={() => navigate('/')}>
          В меню
        </button>
      </div>
    )
  }

  if (!prepare) {
    return <p className="muted center">Раунды готовятся…</p>
  }

  const showWord = word !== null
  const timeToReveal = revealAt - now
  const timeLeftFight = fightEnd - now
  const resolveText = (() => {
    if (!result) return null
    if (result.winnerId === null) return 'Никто не успел — ничья'
    if (result.winnerId === player.id) return `Попал! +1 (${result.reactionMs} мс)`
    return `${nicknameOf(result.winnerId)} быстрее (+1)`
  })()
  const correctText = result
    ? prepare.targets.find((target) => target.id === result.correctTargetId)?.text
    : null

  return (
    <div className="stack">
      <div className="duel-top">
        <span className="round-label">
          Раунд {prepare.round} / {prepare.total}
          {' · '}
          {settings.penaltyEnabled ? 'перезарядка 1.5 с' : 'без перезарядки'}
        </span>
        <span className="duel-opponents">
          {others.map((slot) => (
            <span
              className={`badge ${isPenalized(slot.id) ? 'badge-host' : ''}`}
              key={slot.id}
            >
              {isPenalized(slot.id) ? `${slot.nickname} перезаряжается` : slot.nickname}
            </span>
          ))}
        </span>
      </div>

      <div className="scoreboard">
        {[player, ...others].map((slot) => (
          <div className="score-card" key={slot.id}>
            <span className="muted small">
              {slot.nickname}
              {slot.id === player.id ? ' (ты)' : ''}
            </span>
            <strong>{score[slot.id] ?? 0}</strong>
            {isPenalized(slot.id) && (
              <span className="muted small">перезарядка…</span>
            )}
          </div>
        ))}
      </div>

      <div className={`word-sign ${showWord ? '' : 'hidden-word'}`}>
        {showWord ? word : 'Прицеливайся!'}
      </div>

      <div className="countdown">
        {!showWord && timeToReveal > prepare.revealIn
          ? `Раунд ${prepare.round}`
          : !showWord
            ? Math.max(1, Math.ceil(timeToReveal / 1000))
            : `${Math.max(0, Math.ceil(timeLeftFight / 1000))} с`}
      </div>

      <p className={`result-banner ${result?.winnerId === player.id ? 'ok' : result ? 'muted' : ''}`}>
        {screen === 'resolve' ? resolveText : showWord ? 'ОГОНЬ!' : ''}
      </p>

      {screen === 'resolve' && correctText && (
        <p className="center">
          Верный ответ: <strong className="ok">{correctText}</strong>
        </p>
      )}

      <div className="targets" onContextMenu={(event) => event.preventDefault()}>
        {prepare.targets.map((target) => {
          const isCorrectReveal =
            screen === 'resolve' && result != null && target.id === result.correctTargetId
          const wasMyShot = target.id === lastShotId
          return (
            <button
              key={target.id}
              className={[
                'target',
                shaking && wasMyShot ? 'target-shake' : '',
                screen === 'resolve' && isCorrectReveal ? 'target-flash' : '',
                screen === 'resolve' && wasMyShot && !isCorrectReveal ? 'target-miss' : '',
              ]
                .filter(Boolean)
                .join(' ')}
              disabled={screen !== 'aim' || inCooldown}
              onClick={() => shoot(target.id)}
            >
              {target.text}
            </button>
          )
        })}
      </div>

      <div className="cooldown-bar" style={{ width: inCooldown ? `${(cooldownLeft / 1500) * 100}%` : '0%' }} />

      <p className="status-line">
        {!connected ? (
          <span className="error">Связь потеряна — вернись в меню и зайди снова.</span>
        ) : inCooldown ? (
          `Перезарядка ${(cooldownLeft / 1000).toFixed(1)} с…`
        ) : showWord ? (
          'Лови перевод, пока не истёк таймер!'
        ) : (
          'Запомни мишени…'
        )}
      </p>
    </div>
  )
}