import { useCallback, useEffect, useState } from 'react';
import { api } from '../api.js';
import { formatBytes } from '../utils.js';

export default function NodesPage() {
  const [nodes, setNodes] = useState([]);
  const [cluster, setCluster] = useState(null);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    try {
      setNodes(await api('/api/nodes'));
      setCluster(await api('/api/cluster'));
    } catch (err) {
      setError(err.message);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  async function recover() {
    setError('');
    try {
      const result = await api('/api/cluster/recover', { method: 'POST' });
      setMessage('Создано копий: ' + result.copiesCreated);
      await load();
    } catch (err) {
      setError(err.message);
    }
  }

  async function verify() {
    setError('');
    try {
      const result = await api('/api/cluster/verify', { method: 'POST' });
      setMessage('Проверено копий: ' + result.checked + ', повреждено: ' + result.corrupted);
      await load();
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <div className="card">
      <h1>Узлы хранения</h1>
      {cluster && (
        <p>
          Узлов доступно: {cluster.nodesOnline} из {cluster.nodesTotal}. Фрагментов: {cluster.chunks}. Не хватает
          копий у фрагментов: {cluster.underReplicated}.
        </p>
      )}
      <div className="toolbar">
        <button className="btn-small" onClick={recover}>Восстановить копии</button>
        <button className="btn-small" onClick={verify}>Проверить целостность</button>
        <button className="btn-small" onClick={load}>Обновить</button>
      </div>
      {message && <p className="hint">{message}</p>}
      {error && <div className="error">{error}</div>}
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Адрес</th>
              <th>Статус</th>
              <th>Занято</th>
              <th>Фрагментов</th>
              <th>Последний сигнал</th>
            </tr>
          </thead>
          <tbody>
            {nodes.map((n) => (
              <tr key={n.id}>
                <td>{n.address.replace('http://', '')}</td>
                <td>{n.status === 'ONLINE' ? 'доступен' : 'недоступен'}</td>
                <td>{formatBytes(n.usedBytes)} из {formatBytes(n.capacityBytes)}</td>
                <td>{n.chunkCount}</td>
                <td>{n.lastHeartbeat ? new Date(n.lastHeartbeat).toLocaleTimeString('ru-RU') : 'нет'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
