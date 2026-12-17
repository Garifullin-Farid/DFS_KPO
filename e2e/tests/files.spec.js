import fs from 'node:fs';
import { expect, test } from '@playwright/test';
import { logout, register, uniqueEmail } from './helpers.js';

async function openFiles(page) {
  await register(page, uniqueEmail());
  await page.getByRole('link', { name: 'Файлы' }).click();
  await expect(page.getByRole('heading', { name: 'Файлы' })).toBeVisible();
}

async function uploadFile(page, name, buffer) {
  await page.locator('input[type=file]').setInputFiles({ name, mimeType: 'application/octet-stream', buffer });
  await expect(page.getByRole('cell', { name, exact: true })).toBeVisible({ timeout: 30000 });
}

test('файл делится на фрагменты, копируется на два узла, скачивается и удаляется', async ({ page }) => {
  const content = Buffer.alloc(9 * 1024 * 1024, 'x');
  await openFiles(page);

  await uploadFile(page, 'big.bin', content);

  await page.getByRole('button', { name: 'Фрагменты' }).click();
  await expect(page.getByRole('heading', { name: 'big.bin: фрагменты (3)' })).toBeVisible();
  const rows = page.getByRole('table').nth(1).locator('tbody tr');
  await expect(rows).toHaveCount(3);
  const copies = await rows.locator('td:nth-child(3)').allTextContents();
  expect(copies).toEqual(['2', '2', '2']);
  const nodeCells = await rows.locator('td:nth-child(4)').allTextContents();
  for (const cell of nodeCells) {
    const names = cell.split(', ');
    expect(names).toHaveLength(2);
    expect(new Set(names).size).toBe(2);
  }

  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Скачать' }).click(),
  ]);
  expect(download.suggestedFilename()).toBe('big.bin');
  expect(fs.readFileSync(await download.path()).equals(content)).toBe(true);

  await page.getByRole('link', { name: 'Профиль' }).click();
  await expect(page.getByText(/Занято 9,0 МБ/)).toBeVisible();

  await page.getByRole('link', { name: 'Файлы' }).click();
  page.once('dialog', (dialog) => dialog.accept());
  await page.getByRole('button', { name: 'Удалить' }).click();
  await expect(page.getByText('Файлов пока нет.')).toBeVisible();

  await page.getByRole('link', { name: 'Профиль' }).click();
  await expect(page.getByText(/Занято 0 Б/)).toBeVisible();
});

test('пользователь не видит чужие файлы', async ({ page }) => {
  await openFiles(page);
  await uploadFile(page, 'secret.txt', Buffer.from('private'));
  await logout(page);

  await openFiles(page);

  await expect(page.getByText('Файлов пока нет.')).toBeVisible();
});

test('страница узлов показывает три узла хранения', async ({ page }) => {
  await register(page, uniqueEmail());

  await page.getByRole('link', { name: 'Узлы' }).click();

  await expect(page.locator('tbody tr')).toHaveCount(3);
  await expect(page.getByText('storage-node-1:8081')).toBeVisible();
  await expect(page.getByText('storage-node-3:8081')).toBeVisible();
});

test('поиск находит файл по части имени', async ({ page }) => {
  await openFiles(page);
  await uploadFile(page, 'quarterly-report.txt', Buffer.from('report'));
  await uploadFile(page, 'photo.png', Buffer.from('image'));

  await page.getByLabel('Поиск по имени').fill('REPORT');
  await page.getByRole('button', { name: 'Найти' }).click();

  await expect(page.getByRole('cell', { name: 'quarterly-report.txt' })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'photo.png' })).toHaveCount(0);
});

test('страница узлов показывает состояние кластера', async ({ page }) => {
  await register(page, uniqueEmail());

  await page.getByRole('link', { name: 'Узлы' }).click();

  await expect(page.getByText(/Узлов доступно: 3 из 3/)).toBeVisible();
  await expect(page.getByRole('button', { name: 'Проверить целостность' })).toBeVisible();
});
