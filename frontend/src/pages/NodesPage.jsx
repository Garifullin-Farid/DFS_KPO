import { useEffect, useState } from 'react';
import { api } from '../api.js';
import { formatBytes } from '../utils.js';

export default function NodesPage() {
  const [nodes, setNodes] = useState([]);
  const [error, setError] = useState('');

  useEffect(() => {
    api('/api/nodes')
      .then(setNodes)
      .catch((err) => setError(err.message));
  }, []);

  return (
    <div className="card">
      <h1>Узлы хранения</h1>
      {error && <div className="error">{error}</div>}
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Адрес</th>
              <th>Статус</th>
              <th>Ёмкость</th>
              <th>Фрагментов</th>
            </tr>
          </thead>
          <tbody>
            {nodes.map((n) => (
              <tr key={n.id}>
                <td>{n.address.replace('http://', '')}</td>
                <td>{n.status === 'ONLINE' ? 'доступен' : 'недоступен'}</td>
                <td>{formatBytes(n.capacityBytes)}</td>
                <td>{n.chunkCount}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
