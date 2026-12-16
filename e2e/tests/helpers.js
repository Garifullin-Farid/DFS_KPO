export const PASSWORD = 'password123';

export function uniqueEmail() {
  return 'e2e-' + Date.now() + '-' + Math.floor(Math.random() * 1000000) + '@example.com';
}

export async function register(page, email, password = PASSWORD) {
  await page.goto('/register');
  await page.getByLabel('Почта').fill(email);
  await page.getByLabel('Пароль (не менее 8 символов)').fill(password);
  await page.getByLabel('Повторите пароль').fill(password);
  await page.getByRole('button', { name: 'Зарегистрироваться' }).click();
}

export async function login(page, email, password) {
  await page.goto('/login');
  await page.getByLabel('Почта').fill(email);
  await page.getByLabel('Пароль', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Войти' }).click();
}

export async function logout(page) {
  await page.getByRole('button', { name: 'Выйти' }).click();
}
