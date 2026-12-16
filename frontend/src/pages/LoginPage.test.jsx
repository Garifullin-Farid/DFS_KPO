import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { getToken } from '../api.js';
import { renderApp, stubApi } from '../test-utils.jsx';

async function fillAndSubmit(user, email, password) {
  await user.type(screen.getByLabelText('Почта'), email);
  await user.type(screen.getByLabelText('Пароль'), password);
  await user.click(screen.getByRole('button', { name: 'Войти' }));
}

describe('страница входа', () => {
  it('показывает ошибку при неверном пароле', async () => {
    stubApi({ 'POST /api/auth/login': { status: 401, body: { message: 'Неверная почта или пароль' } } });
    renderApp('/login');

    await fillAndSubmit(userEvent.setup(), 'a@example.com', 'wrong-password');

    expect(await screen.findByText('Неверная почта или пароль')).toBeInTheDocument();
    expect(getToken()).toBeNull();
  });

  it('после входа открывает профиль и сохраняет токен', async () => {
    stubApi({
      'POST /api/auth/login': { status: 200, body: { token: 'tkn', expiresInSeconds: 60, email: 'a@example.com' } },
      'GET /api/profile': {
        body: { id: 1, email: 'a@example.com', quotaBytes: 1073741824, usedBytes: 0, freeBytes: 1073741824,
          createdAt: '2026-12-01T10:00:00Z' },
      },
    });
    renderApp('/login');

    await fillAndSubmit(userEvent.setup(), 'a@example.com', 'password123');

    expect(await screen.findByRole('heading', { name: 'Профиль' })).toBeInTheDocument();
    expect(getToken()).toBe('tkn');
  });

  it('содержит ссылку на регистрацию', () => {
    renderApp('/login');

    expect(screen.getByRole('link', { name: 'Зарегистрироваться' })).toHaveAttribute('href', '/register');
  });
});
