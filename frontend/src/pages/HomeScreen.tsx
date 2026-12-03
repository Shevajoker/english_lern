import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import type { Player } from '../auth'

export default function HomeScreen({ player }: { player: Player }) {
  const [code, setCode] = useState('')
  const navigate = useNavigate()

  const join = () => {
    const normalized = code.trim().toUpperCase()
    if (normalized.length === 6) {
      navigate(`/join/${normalized}`)
    }
  }

  return (
    <div className="stack">
      <h1 className="title">
        ДУЭЛЬ
        <span className="title-sub">на словах</span>
      </h1>
      <p className="muted center">@{player.nickname}</p>

      <Link className="btn card-btn" to="/lists">
        📚 Мои списки слов
      </Link>
      <Link className="btn btn-primary card-btn" to="/create">
        🎯 Создать игру
      </Link>

      <div className="card">
        <label className="label" htmlFor="join-code">
          Код приглашения
        </label>
        <div className="row">
          <input
            id="join-code"
            className="input code-input"
            value={code}
            maxLength={6}
            placeholder="ABC123"
            onChange={(e) => setCode(e.target.value.toUpperCase())}
            onKeyDown={(e) => e.key === 'Enter' && join()}
          />
          <button className="btn btn-primary btn-inline" disabled={code.trim().length !== 6} onClick={join}>
            Войти
          </button>
        </div>
      </div>
    </div>
  )
}