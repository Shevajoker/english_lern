import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api, type ListSummary } from '../api'

export default function ListsPage() {
  const [lists, setLists] = useState<ListSummary[] | null>(null)
  const [name, setName] = useState('')
  const [error, setError] = useState<string | null>(null)
  const navigate = useNavigate()

  const load = useCallback(() => {
    api<ListSummary[]>('/lists')
      .then(setLists)
      .catch((e: Error) => setError(e.message))
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const create = async () => {
    const trimmed = name.trim()
    if (!trimmed) return
    setError(null)
    try {
      const created = await api<ListSummary>('/lists', { method: 'POST', body: { name: trimmed } })
      setName('')
      navigate(`/lists/${created.id}`)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Не удалось создать список')
    }
  }

  const remove = async (list: ListSummary) => {
    if (!window.confirm(`Удалить список «${list.name}»?`)) return
    try {
      await api<void>(`/lists/${list.id}`, { method: 'DELETE' })
      setLists((current) => (current ?? []).filter((item) => item.id !== list.id))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Не удалось удалить')
    }
  }

  return (
    <div className="stack">
      <div className="row space-between">
        <h2 className="heading">Списки слов</h2>
        <Link className="link" to="/">
          ← Меню
        </Link>
      </div>

      <div className="card">
        <label className="label" htmlFor="new-list">
          Новый список
        </label>
        <div className="row">
          <input
            id="new-list"
            className="input"
            value={name}
            maxLength={64}
            placeholder="Например, Английский B1"
            onChange={(e) => setName(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && void create()}
          />
          <button className="btn btn-primary btn-inline" disabled={!name.trim()} onClick={() => void create()}>
            +
          </button>
        </div>
      </div>

      {error && <p className="error">{error}</p>}

      {lists && lists.length === 0 && <p className="muted center">Списков пока нет — создай первый.</p>}

      <div className="card">
        {lists?.map((list) => (
          <div className="list-item" key={list.id}>
            <Link className="list-main" to={`/lists/${list.id}`}>
              <span className="list-name">{list.name}</span>
              <span className="muted">{list.wordCount} слов</span>
            </Link>
            <button className="btn-danger-ghost" onClick={() => void remove(list)} title="Удалить">
              ✕
            </button>
          </div>
        ))}
      </div>
    </div>
  )
}