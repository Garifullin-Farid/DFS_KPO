import { useEffect, useState } from 'react';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { formatBytes } from '../utils.js';

export default function ProfilePage() {
  const { logout } = useAuth();
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let cancelled = false;
    api('/api/profile')
      .then((data) => {
        if (!cancelled) setProfile(data);
      })
      .catch((err) => {
        if (cancelled) return;
        if (err.status === 401) {
          logout();
        } else {
          setError(err.message);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [logout]);

  if (error) {
    return <div className="error">{error}</div>;
  }
  if (!profile) {
    return <p>Загрузка...</p>;
  }

  const percent = profile.quotaBytes > 0 ? Math.min(100, (profile.usedBytes / profile.quotaBytes) * 100) : 0;
  const created = new Date(profile.createdAt).toLocaleDateString('ru-RU');

  return (
    <div className="card">
      <h1>Профиль</h1>
      <p><b>Почта:</b> {profile.email}</p>
      <p><b>Дата регистрации:</b> {created}</p>

      <h2>Дисковое пространство</h2>
      <div className="quota-bar" role="progressbar" aria-valuenow={Math.round(percent)} aria-valuemin="0" aria-valuemax="100">
        <div className="quota-fill" style={{ width: percent + '%' }} />
      </div>
      <p>
        Занято {formatBytes(profile.usedBytes)} из {formatBytes(profile.quotaBytes)}
        {' '}(свободно {formatBytes(profile.freeBytes)})
      </p>
    </div>
  );
}
