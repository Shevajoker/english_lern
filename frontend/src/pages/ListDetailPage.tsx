import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api, ApiError, type BulkResponse, type ListDetail } from '../api'

const REASON_LABELS: Record<string, string> = {
  duplicate: 'дубль',
  no_separator: 'нет разделителя «-»',
  empty: 'пустая половина строки',
}

export default function ListDetailPage() {
  const { id } = useParams<{ id: string }>()
  const [detail, setDetail] = useState<ListDetail | null>(null)
  const [name, setName] = useState('')
  const [bulkOpen, setBulkOpen] = useState(false)
  const [bulkText, setBulkText] = useState('')
  const [bulkResult, setBulkResult] = useState<BulkResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const navigate = useNavigate()

  const load = useCallback(() => {
    if (!id) return
    api<ListDetail>(`/lists/${id}`)
      .then((data) => {
        setDetail(data)
        setName(data.name)
      })
      .catch((e: Error) => setError(e.message))
  }, [id])

  useEffect(() => {
    load()
  }, [load])

  const saveName = async () => {
    if (!id || !name.trim()) return
    try {
      await api(`/lists/${id}`, { method: 'PUT', body: { name: name.trim() } })
      load()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Не удалось переименовать')
    }
  }

  const importBulk = async () => {
    if (!id || !bulkText.trim()) return
    setError(null)
    setBulkResult(null)
    try {
      const result = await api<BulkResponse>(`/lists/${id}/words/bulk`, {
        method: 'POST',
        body: { text: bulkText },
      })
      setBulkResult(result)
      setBulkText('')
      load()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Импорт не удался')
    }
  }

  const remove = async () => {
    if (!id || !detail) return
    if (!window.confirm(`Удалить список «${detail.name}»?`)) return
    try {
      await api<void>(`/lists/${id}`, { method: 'DELETE' })
      navigate('/lists')
    } catch (e) {
      setError(e instanceof ApiError && e.code === 'list_in_use'
        ? 'Список используется существующей игрой — дождись её конца.'
        : e instanceof Error ? e.message : 'Не удалось удалить')
    }
  }

  if (!detail) {
    return (
      <div className="stack">
        <Link className="link" to="/lists">
          ← К спискам
        </Link>
        {error ? <p className="error">{error}</p> : <p className="muted">Загружаем…</p>}
      </div>
    )
  }

  return (
    <div className="stack">
      <div className="row space-between">
        <Link className="link" to="/lists">
          ← К спискам
        </Link>
        <button className="btn-danger-ghost" onClick={() => void remove()}>
          Удалить список
        </button>
      </div>

      <div className="card">
        <label className="label" htmlFor="list-name">
          Название
        </label>
        <div className="row">
          <input
            id="list-name"
            className="input"
            value={name}
            maxLength={64}
            onChange={(e) => setName(e.target.value)}
          />
          <button className="btn btn-inline" onClick={() => void saveName()}>
            Сохранить
          </button>
        </div>
        <p className="muted">{detail.words.length} слов</p>
      </div>

      {error && <p className="error">{error}</p>}

      <button className="btn" onClick={() => setBulkOpen((open) => !open)}>
        {bulkOpen ? 'Свернуть импорт' : '📥 Импорт слов из буфера'}
      </button>

      {bulkOpen && (
        <div className="card">
          <p className="hint">
            По одной паре в строке: <code>solemn — торжественный</code>. Подойдут дефис, длинное тире
            и «en - ru».
          </p>
          <textarea
            className="textarea"
            rows={8}
            value={bulkText}
            placeholder={'cat - кот\ndog — собака\nsolemn — торжественный'}
            onChange={(e) => setBulkText(e.target.value)}
          />
          <button className="btn btn-primary" disabled={!bulkText.trim()} onClick={() => void importBulk()}>
            Добавить в список
          </button>
          {bulkResult && (
            <div className="bulk-result">
              <p className="ok">
                Добавлено: {bulkResult.added}, всего в списке: {bulkResult.total}
              </p>
              {bulkResult.skipped.length > 0 && (
                <ul className="skipped">
                  {bulkResult.skipped.map((line, index) => (
                    <li key={`${line.line}-${index}`}>
                      строка {line.line}: «{line.text}» — {REASON_LABELS[line.reason] ?? line.reason}
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}
        </div>
      )}

      <div className="card">
        {detail.words.length === 0 && <p className="muted">Пока пусто — импортируй пары.</p>}
        <div className="words">
          {detail.words.map((word) => (
            <div className="word-row" key={word.id}>
              <span className="word-en">{word.en}</span>
              <span className="word-arrow">→</span>
              <span className="word-ru">{word.ru}</span>
            </div>
          ))}
        </div>
      </div>

      <Link className="btn btn-primary card-btn" to={`/create?list=${detail.id}`}>
        🎯 Создать игру с этим списком
      </Link>
    </div>
  )
}