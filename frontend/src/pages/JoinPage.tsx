import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api, ApiError } from '../api'

const ERROR_TEXT: Record<string, string> = {
  game_not_found: 'Игра с таким кодом не найдена.',
  game_expired: 'Ссылка приглашения протухла — попроси нового кода.',
  game_not_waiting: 'Игра уже началась.',
  game_full: 'В игре уже два ковбоя.',
  rate_limited: 'Слишком много попыток — подожди минуту.',
}

export default function JoinPage() {
  const { code } = useParams<{ code: string }>()
  const navigate = useNavigate()
  const [error, setError] = useState<string | null>(null)
  const started = useRef(false)

  useEffect(() => {
    if (!code || started.current) return
    started.current = true
    api(`/games/join`, { method: 'POST', body: { code } })
      .then(() => navigate(`/waiting/${code.toUpperCase()}`, { replace: true }))
      .catch((e: unknown) => {
        if (e instanceof ApiError) {
          setError(ERROR_TEXT[e.code] ?? e.message)
        } else {
          setError('Не удалось присоединиться')
        }
      })
  }, [code, navigate])

  return (
    <div className="stack">
      <Link className="link" to="/">
        ← Меню
      </Link>
      <div className="card center-card">
        <p className="muted">Код: <code>{code}</code></p>
        {error ? (
          <>
            <p className="error">{error}</p>
            <Link className="btn card-btn" to="/">
              В меню
            </Link>
          </>
        ) : (
          <p>Присоединяемся к дуэли…</p>
        )}
      </div>
    </div>
  )
}