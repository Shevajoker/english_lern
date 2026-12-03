import type { PlayerSlot } from '../api'
import type { Player } from '../auth'
import type { GameSocket } from '../ws'
import type { GameSettings } from './WaitingPage'

export default function DuelScreen({
  socket,
  settings,
  player,
  opponents,
  code,
}: {
  socket: GameSocket | null
  settings: GameSettings
  player: Player
  opponents: PlayerSlot[]
  code: string
}) {
  void socket
  void code
  return (
    <div className="stack">
      <h2 className="heading center">Выходим на линию!</h2>
      <div className="card center-card">
        <p>
          Раундов: <strong>{settings.rounds}</strong>, мишеней: <strong>{settings.targetCount}</strong>
        </p>
        <p className="muted">
          {settings.penaltyEnabled ? 'Перезарядка включена' : 'Без перезарядки'}
        </p>
        <p className="muted">
          Дуэль: {opponents.map((slot) => slot.nickname).join(' против ')} — скоро начнём, @{player.nickname}.
        </p>
        <p className="hint blink">Раунды готовятся…</p>
      </div>
    </div>
  )
}