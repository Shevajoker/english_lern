import { useState } from 'react'
import { api } from '../api'
import { getDeviceId, setDeviceId, setPlayer, type Player } from '../auth'

interface DeviceResponse {
  deviceId: string
  player: Player
}

export default function NicknameGate({ onRegistered }: { onRegistered: (player: Player) => void }) {
  const [nickname, setNickname] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async () => {
    const trimmed = nickname.trim()
    if (trimmed.length < 2) {
      setError('Нickname минимум 2 символа')
      return
    }
    setBusy(true)
    setError(null)
    try {
      const response = await api<DeviceResponse>('/device', {
        method: 'POST',
        body: { deviceId: getDeviceId(), nickname: trimmed },
      })
      setDeviceId(response.deviceId)
      setPlayer(response.player)
      onRegistered(response.player)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Не удалось войти')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="shell gate">
      <h1 className="title">
        ДУЭЛЬ
        <span className="title-sub">на словах</span>
      </h1>
      <p className="muted center">
        Два ковбоя, пять секунд на выстрел. Кто первый поймает перевод — тот и выиграл.
      </p>
      <div className="card">
        <label className="label" htmlFor="nickname">
          Как тебя звать, ковбой?
        </label>
        <input
          id="nickname"
          className="input"
          value={nickname}
          maxLength={32}
          placeholder="Например, Джесси"
          onChange={(e) => setNickname(e.target.value)}
          onKeyDown={(e) => e.key === 'Enter' && void submit()}
          autoFocus
        />
        {error && <p className="error">{error}</p>}
        <button className="btn btn-primary" disabled={busy} onClick={() => void submit()}>
          {busy ? 'Входим…' : 'Войти в салун'}
        </button>
      </div>
    </div>
  )
}