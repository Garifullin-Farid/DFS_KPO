import { useCallback, useEffect, useRef, useState } from 'react';
import { api, download, upload } from '../api.js';
import { formatBytes } from '../utils.js';

export default function FilesPage() {
  const [files, setFiles] = useState([]);
  const [details, setDetails] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const inputRef = useRef(null);

  const load = useCallback(async () => {
    try {
      setFiles(await api('/api/files'));
    } catch (err) {
      setError(err.message);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  async function handleUpload(e) {
    const file = e.target.files[0];
    if (!file) {
      return;
    }
    setBusy(true);
    setError('');
    try {
      await upload('/api/files', file);
      await load();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
      if (inputRef.current) {
        inputRef.current.value = '';
      }
    }
  }

  async function handleDownload(file) {
    setError('');
    try {
      await download('/api/files/' + file.id + '/download', file.name);
    } catch (err) {
      setError(err.message);
    }
  }

  async function handleDelete(file) {
    if (!window.confirm('Удалить файл «' + file.name + '»?')) {
      return;
    }
    setError('');
    try {
      await api('/api/files/' + file.id, { method: 'DELETE' });
      setDetails(null);
      await load();
    } catch (err) {
      setError(err.message);
    }
  }

  async function handleDetails(file) {
    setError('');
    try {
      setDetails(await api('/api/files/' + file.id));
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <div className="card">
      <h1>Файлы</h1>
      <div className="toolbar">
        <input ref={inputRef} type="file" onChange={handleUpload} disabled={busy} />
        {busy && <span className="hint">Загрузка...</span>}
      </div>
      {error && <div className="error">{error}</div>}
      {files.length === 0 ? (
        <p className="hint">Файлов пока нет.</p>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Имя</th>
                <th>Размер</th>
                <th>Дата</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {files.map((f) => (
                <tr key={f.id}>
                  <td>{f.name}</td>
                  <td>{formatBytes(f.sizeBytes)}</td>
                  <td>{new Date(f.createdAt).toLocaleString('ru-RU')}</td>
                  <td className="actions">
                    <button className="btn-small" onClick={() => handleDownload(f)}>Скачать</button>
                    <button className="btn-small" onClick={() => handleDetails(f)}>Фрагменты</button>
                    <button className="btn-small" onClick={() => handleDelete(f)}>Удалить</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {details && (
        <div>
          <h2>{details.name}: фрагменты ({details.chunks.length})</h2>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>№</th>
                  <th>Размер</th>
                  <th>Узел</th>
                  <th>SHA-256</th>
                </tr>
              </thead>
              <tbody>
                {details.chunks.map((c) => (
                  <tr key={c.chunkId}>
                    <td>{c.index}</td>
                    <td>{formatBytes(c.sizeBytes)}</td>
                    <td>{c.node.replace('http://', '')}</td>
                    <td className="mono">{c.sha256.slice(0, 16)}...</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
