import { useEffect, useState } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { LOGOUT_EVENT, getPlayer, type Player } from './auth'
import CreateGamePage from './pages/CreateGamePage'
import HomeScreen from './pages/HomeScreen'
import JoinPage from './pages/JoinPage'
import ListDetailPage from './pages/ListDetailPage'
import ListsPage from './pages/ListsPage'
import NicknameGate from './pages/NicknameGate'
import WaitingPage from './pages/WaitingPage'

export default function App() {
  const [player, setPlayer] = useState<Player | null>(getPlayer())

  useEffect(() => {
    const onLogout = () => setPlayer(null)
    window.addEventListener(LOGOUT_EVENT, onLogout)
    return () => window.removeEventListener(LOGOUT_EVENT, onLogout)
  }, [])

  if (!player) {
    return <NicknameGate onRegistered={setPlayer} />
  }

  return (
    <div className="shell">
      <Routes>
        <Route path="/" element={<HomeScreen player={player} />} />
        <Route path="/lists" element={<ListsPage />} />
        <Route path="/lists/:id" element={<ListDetailPage />} />
        <Route path="/create" element={<CreateGamePage />} />
        <Route path="/join/:code" element={<JoinPage />} />
        <Route path="/waiting/:code" element={<WaitingPage player={player} />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </div>
  )
}