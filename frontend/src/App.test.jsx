import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { setToken } from './api.js';
import { renderApp, stubApi } from './test-utils.jsx';

const PROFILE = {
  id: 1,
  email: 'a@example.com',
  quotaBytes: 1073741824,
  usedBytes: 524288000,
  freeBytes: 549453824,
  createdAt: '2026-12-01T10:00:00Z',
};

describe('маршрутизация', () => {
  it('гость перенаправляется на страницу входа', () => {
    renderApp('/files');

    expect(screen.getByRole('heading', { name: 'Вход' })).toBeInTheDocument();
  });

  it('профиль показывает занятое место', async () => {
    setToken('tkn');
    stubApi({ 'GET /api/profile': { body: PROFILE } });
    renderApp('/');

    expect(await screen.findByText(/Занято 500,0 МБ из 1,0 ГБ/)).toBeInTheDocument();
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '49');
  });

  it('выход возвращает на страницу входа', async () => {
    setToken('tkn');
    stubApi({ 'GET /api/profile': { body: PROFILE } });
    renderApp('/');
    await screen.findByRole('heading', { name: 'Профиль' });

    await userEvent.setup().click(screen.getByRole('button', { name: 'Выйти' }));

    expect(screen.getByRole('heading', { name: 'Вход' })).toBeInTheDocument();
  });
});

describe('страница файлов', () => {
  const file = { id: 1, name: 'a.txt', sizeBytes: 2048, createdAt: '2026-12-01T10:00:00Z' };

  it('показывает список файлов и пустое состояние', async () => {
    setToken('tkn');
    stubApi({ 'GET /api/files': { body: [] } });
    renderApp('/files');

    expect(await screen.findByText('Файлов пока нет.')).toBeInTheDocument();
  });

  it('показывает фрагменты файла и узлы', async () => {
    setToken('tkn');
    stubApi({
      'GET /api/files': { body: [file] },
      'GET /api/files/1': {
        body: {
          ...file,
          sha256: 'abc',
          chunks: [{ index: 0, chunkId: 5, sizeBytes: 2048, sha256: 'a'.repeat(64), node: 'http://storage-node-1:8081' }],
        },
      },
    });
    renderApp('/files');

    expect(await screen.findByText('a.txt')).toBeInTheDocument();
    expect(screen.getByText('2,0 КБ')).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Фрагменты' }));

    expect(await screen.findByText('a.txt: фрагменты (1)')).toBeInTheDocument();
    expect(screen.getByText('storage-node-1:8081')).toBeInTheDocument();
  });

  it('удаляет файл после подтверждения', async () => {
    setToken('tkn');
    let files = [file];
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const fetchMock = stubApi({
      'GET /api/files': { body: () => files },
      'DELETE /api/files/1': {
        status: 204,
        body: () => {
          files = [];
        },
      },
    });
    renderApp('/files');
    await screen.findByText('a.txt');

    await userEvent.setup().click(screen.getByRole('button', { name: 'Удалить' }));

    expect(await screen.findByText('Файлов пока нет.')).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith('/api/files/1', expect.objectContaining({ method: 'DELETE' }));
  });

  it('отправляет выбранный файл на сервер', async () => {
    setToken('tkn');
    const fetchMock = stubApi({
      'GET /api/files': { body: [] },
      'POST /api/files': { status: 201, body: file },
    });
    const { container } = renderApp('/files');
    await screen.findByText('Файлов пока нет.');

    await userEvent.setup().upload(
      container.querySelector('input[type=file]'),
      new File(['hello'], 'a.txt', { type: 'text/plain' })
    );

    const post = fetchMock.mock.calls.find(([, options]) => options && options.method === 'POST');
    expect(post[0]).toBe('/api/files');
    expect(post[1].body).toBeInstanceOf(FormData);
  });
});
