import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, getToken, setToken } from './api.js';

function mockFetch(status, body) {
  const fn = vi.fn().mockResolvedValue({
    ok: status >= 200 && status < 300,
    status,
    text: () => Promise.resolve(body === undefined ? '' : JSON.stringify(body)),
  });
  vi.stubGlobal('fetch', fn);
  return fn;
}

describe('api', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('добавляет токен в заголовок запроса', async () => {
    setToken('abc');
    const fn = mockFetch(200, {});

    await api('/api/profile');

    expect(fn.mock.calls[0][1].headers.Authorization).toBe('Bearer abc');
  });

  it('отправляет тело запроса в формате JSON', async () => {
    const fn = mockFetch(200, {});

    await api('/api/auth/login', { method: 'POST', body: { email: 'a@b.c' } });

    const options = fn.mock.calls[0][1];
    expect(options.method).toBe('POST');
    expect(options.headers['Content-Type']).toBe('application/json');
    expect(options.body).toBe('{"email":"a@b.c"}');
  });

  it('возвращает разобранный JSON', async () => {
    mockFetch(200, { id: 1 });

    expect(await api('/api/files')).toEqual({ id: 1 });
  });

  it('берёт текст ошибки из ответа сервера', async () => {
    mockFetch(409, { message: 'Почта занята' });

    await expect(api('/api/auth/register')).rejects.toMatchObject({ message: 'Почта занята', status: 409 });
  });

  it('использует стандартное сообщение, если тела нет', async () => {
    mockFetch(500);

    await expect(api('/api/files')).rejects.toThrow('Ошибка запроса (500)');
  });

  it('сообщает о недоступности сервера', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('down')));

    await expect(api('/api/files')).rejects.toThrow('Не удалось связаться с сервером');
  });

  it('сохраняет и удаляет токен', () => {
    setToken('t');
    expect(getToken()).toBe('t');

    setToken(null);
    expect(getToken()).toBeNull();
  });
});
