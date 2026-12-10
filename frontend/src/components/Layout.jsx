import { NavLink, Navigate, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth.jsx';

export default function Layout() {
  const { isAuth, logout } = useAuth();
  const navigate = useNavigate();

  if (!isAuth) {
    return <Navigate to="/login" replace />;
  }

  function handleLogout() {
    logout();
    navigate('/login');
  }

  const linkClass = ({ isActive }) => 'nav-link' + (isActive ? ' active' : '');

  return (
    <div className="app">
      <header className="header">
        <div className="brand">Хранилище файлов</div>
        <nav className="nav">
          <NavLink to="/" end className={linkClass}>Профиль</NavLink>
          <NavLink to="/files" className={linkClass}>Файлы</NavLink>
          <NavLink to="/nodes" className={linkClass}>Узлы</NavLink>
        </nav>
        <button className="btn btn-secondary" onClick={handleLogout}>Выйти</button>
      </header>
      <main className="container">
        <Outlet />
      </main>
    </div>
  );
}
