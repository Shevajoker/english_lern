import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api, ApiError, type GameCreateResponse, type ListSummary } from '../api'

interface Draft {
  listId: string
  rounds: number
  targetCount: number
  penaltyEnabled: boolean
  maxPlayers: number
}

const DRAFT_KEY = 'wd.gameDraft'
const PRESET_ROUNDS = [5, 10, 15]
const PLAYER_COUNTS = [2, 3, 4, 5, 6]

function loadDraft(): Draft {
  const base: Draft = { listId: '', rounds: 10, targetCount: 4, penaltyEnabled: true, maxPlayers: 2 }
  try {
    const raw = localStorage.getItem(DRAFT_KEY)
    return raw ? { ...base, ...(JSON.parse(raw) as Draft) } : base
  } catch {
    return base
  }
}

export default function CreateGamePage() {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const initial = useMemo(() => loadDraft(), [])
  const [lists, setLists] = useState<ListSummary[] | null>(null)
  const [listId, setListId] = useState(params.get('list') ?? initial.listId)
  const [rounds, setRounds] = useState(initial.rounds)
  const [customRounds, setCustomRounds] = useState(
    PRESET_ROUNDS.includes(initial.rounds) ? '' : String(initial.rounds),
  )
  const [targetCount, setTargetCount] = useState(initial.targetCount)
  const [penaltyEnabled, setPenaltyEnabled] = useState(initial.penaltyEnabled)
  const [maxPlayers, setMaxPlayers] = useState(initial.maxPlayers)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api<ListSummary[]>('/lists')
      .then((data) => {
        setLists(data)
        if (!listId && data.length > 0) {
          const paramList = params.get('list')
          setListId(paramList ?? data[0].id)
        }
      })
      .catch((e: Error) => setError(e.message))
  }, [listId, params])

  useEffect(() => {
    localStorage.setItem(
      DRAFT_KEY,
      JSON.stringify({ listId, rounds, targetCount, penaltyEnabled, maxPlayers } satisfies Draft),
    )
  }, [listId, rounds, targetCount, penaltyEnabled, maxPlayers])

  const selected = lists?.find((list) => list.id === listId) ?? null

  const applyPreset = (value: number) => {
    setRounds(value)
    setCustomRounds('')
  }

  const onCustom = (value: string) => {
    setCustomRounds(value)
    const parsed = Number(value)
    if (Number.isFinite(parsed) && parsed >= 1 && parsed <= 60) {
      setRounds(parsed)
    }
  }

  const tooShort = selected != null && selected.wordCount < targetCount

  const create = async () => {
    if (!listId) return
    setBusy(true)
    setError(null)
    try {
      const created = await api<GameCreateResponse>('/games', {
        method: 'POST',
        body: { listId, rounds, targetCount, penaltyEnabled, maxPlayers },
      })
      navigate(`/waiting/${created.code}`)
    } catch (e) {
      if (e instanceof ApiError && e.code === 'list_too_short') {
        setError('В списке слишком мало слов с переводом для такого числа мишеней.')
      } else {
        setError(e instanceof Error ? e.message : 'Не удалось создать игру')
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="stack">
      <div className="row space-between">
        <h2 className="heading">Новая дуэль</h2>
        <Link className="link" to="/">
          ← Меню
        </Link>
      </div>

      <div className="card">
        <span className="label">Список слов</span>
        {lists && lists.length === 0 && (
          <p className="muted">
            Нет списков — <Link className="link" to="/lists">создай</Link> и набери пары.
          </p>
        )}
        <div className="choices">
          {lists?.map((list) => (
            <button
              key={list.id}
              className={`choice ${list.id === listId ? 'choice-on' : ''}`}
              onClick={() => setListId(list.id)}
            >
              {list.name}
              <span className="muted small"> · {list.wordCount} слов</span>
            </button>
          ))}
        </div>
        {tooShort && (
          <p className="error">
            В списке {selected?.wordCount} слов — для {targetCount} мишеней нужно минимум столько же.
          </p>
        )}
      </div>

      <div className="card">
        <span className="label">Раундов</span>
        <div className="choices">
          {PRESET_ROUNDS.map((value) => (
            <button
              key={value}
              className={`choice ${rounds === value && !customRounds ? 'choice-on' : ''}`}
              onClick={() => applyPreset(value)}
            >
              {value}
            </button>
          ))}
          <input
            className="input custom-input"
            type="number"
            min={1}
            max={60}
            placeholder="своё"
            value={customRounds}
            onChange={(e) => onCustom(e.target.value)}
          />
        </div>

        <span className="label">Мишеней в раунде</span>
        <div className="choices">
          {[3, 4, 5, 6].map((value) => (
            <button
              key={value}
              className={`choice ${targetCount === value ? 'choice-on' : ''}`}
              onClick={() => setTargetCount(value)}
            >
              {value}
            </button>
          ))}
        </div>

        <span className="label">Игроков в партии</span>
        <div className="choices">
          {PLAYER_COUNTS.map((value) => (
            <button
              key={value}
              className={`choice ${maxPlayers === value ? 'choice-on' : ''}`}
              onClick={() => setMaxPlayers(value)}
            >
              {value}
            </button>
          ))}
        </div>

        <label className="toggle">
          <input
            type="checkbox"
            checked={penaltyEnabled}
            onChange={(e) => setPenaltyEnabled(e.target.checked)}
          />
          Перезарядка 1.5 с за промах
        </label>
      </div>

      {error && <p className="error">{error}</p>}

      <button
        className="btn btn-primary card-btn"
        disabled={busy || !listId || tooShort}
        onClick={() => void create()}
      >
        {busy ? 'Создаём…' : 'Создать игру'}
      </button>
    </div>
  )
}