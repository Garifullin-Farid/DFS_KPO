import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { getToken } from '../api.js';
import { renderApp, stubApi } from '../test-utils.jsx';

async function fill(user, email, password, repeat) {
  await user.type(screen.getByLabelText('Почта'), email);
  await user.type(screen.getByLabelText('Пароль (не менее 8 символов)'), password);
  await user.type(screen.getByLabelText('Повторите пароль'), repeat);
  await user.click(screen.getByRole('button', { name: 'Зарегистрироваться' }));
}

describe('страница регистрации', () => {
  it('не отправляет запрос, если пароли не совпадают', async () => {
    const fetchMock = stubApi({});
    renderApp('/register');

    await fill(userEvent.setup(), 'a@example.com', 'password123', 'password124');

    expect(screen.getByText('Пароли не совпадают')).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('не принимает короткий пароль', async () => {
    const fetchMock = stubApi({});
    renderApp('/register');

    await fill(userEvent.setup(), 'a@example.com', 'short', 'short');

    expect(screen.getByText('Пароль должен содержать не менее 8 символов')).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('показывает ошибку, если почта уже занята', async () => {
    stubApi({
      'POST /api/auth/register': {
        status: 409,
        body: { message: 'Пользователь с такой почтой уже зарегистрирован' },
      },
    });
    renderApp('/register');

    await fill(userEvent.setup(), 'a@example.com', 'password123', 'password123');

    expect(await screen.findByText('Пользователь с такой почтой уже зарегистрирован')).toBeInTheDocument();
  });

  it('после регистрации открывает профиль', async () => {
    stubApi({
      'POST /api/auth/register': { status: 201, body: { token: 'tkn', expiresInSeconds: 60, email: 'a@example.com' } },
      'GET /api/profile': {
        body: { id: 1, email: 'a@example.com', quotaBytes: 1073741824, usedBytes: 0, freeBytes: 1073741824,
          createdAt: '2026-12-01T10:00:00Z' },
      },
    });
    renderApp('/register');

    await fill(userEvent.setup(), 'a@example.com', 'password123', 'password123');

    expect(await screen.findByRole('heading', { name: 'Профиль' })).toBeInTheDocument();
    expect(getToken()).toBe('tkn');
  });
});
