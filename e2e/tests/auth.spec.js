import { expect, test } from '@playwright/test';
import { PASSWORD, login, logout, register, uniqueEmail } from './helpers.js';

test('гость перенаправляется на страницу входа', async ({ page }) => {
  await page.goto('/files');

  await expect(page).toHaveURL(/\/login$/);
  await expect(page.getByRole('heading', { name: 'Вход' })).toBeVisible();
});

test('регистрация открывает профиль с квотой', async ({ page }) => {
  await register(page, uniqueEmail());

  await expect(page.getByRole('heading', { name: 'Профиль' })).toBeVisible();
  await expect(page.getByText(/Занято 0 Б из 1,0 ГБ/)).toBeVisible();
});

test('выход и повторный вход', async ({ page }) => {
  const email = uniqueEmail();
  await register(page, email);
  await logout(page);
  await expect(page).toHaveURL(/\/login$/);

  await login(page, email, PASSWORD);

  await expect(page.getByRole('heading', { name: 'Профиль' })).toBeVisible();
});

test('неверный пароль не пускает в систему', async ({ page }) => {
  const email = uniqueEmail();
  await register(page, email);
  await logout(page);

  await login(page, email, 'wrong-password');

  await expect(page.getByText('Неверная почта или пароль')).toBeVisible();
  await expect(page).toHaveURL(/\/login$/);
});

test('повторная регистрация с той же почтой невозможна', async ({ page }) => {
  const email = uniqueEmail();
  await register(page, email);
  await logout(page);

  await register(page, email);

  await expect(page.getByText('Пользователь с такой почтой уже зарегистрирован')).toBeVisible();
});

test('короткий пароль отклоняется', async ({ page }) => {
  await register(page, uniqueEmail(), 'short');

  await expect(page.getByText('Пароль должен содержать не менее 8 символов')).toBeVisible();
});
