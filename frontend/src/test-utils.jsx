import { render } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { vi } from 'vitest';
import App from './App.jsx';
import { AuthProvider } from './auth.jsx';

function response(status, body) {
  return {
    ok: status >= 200 && status < 300,
    status,
    text: () => Promise.resolve(body === undefined ? '' : JSON.stringify(body)),
  };
}

export function stubApi(routes) {
  const fn = vi.fn((path, options = {}) => {
    const key = (options.method || 'GET') + ' ' + path;
    const route = routes[key];
    if (!route) {
      return Promise.resolve(response(404, { message: 'Не найдено: ' + key }));
    }
    const body = typeof route.body === 'function' ? route.body() : route.body;
    return Promise.resolve(response(route.status ?? 200, body));
  });
  vi.stubGlobal('fetch', fn);
  return fn;
}

export function renderApp(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        <App />
      </AuthProvider>
    </MemoryRouter>
  );
}
