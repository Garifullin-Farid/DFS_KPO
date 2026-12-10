import { describe, expect, it } from 'vitest';
import { formatBytes } from './utils.js';

describe('formatBytes', () => {
  it('показывает байты без дробной части', () => {
    expect(formatBytes(0)).toBe('0 Б');
    expect(formatBytes(512)).toBe('512 Б');
  });

  it('переводит в килобайты и мегабайты', () => {
    expect(formatBytes(1536)).toBe('1,5 КБ');
    expect(formatBytes(1048576)).toBe('1,0 МБ');
  });

  it('переводит в гигабайты', () => {
    expect(formatBytes(1073741824)).toBe('1,0 ГБ');
  });

  it('безопасно обрабатывает некорректные значения', () => {
    expect(formatBytes(undefined)).toBe('0 Б');
    expect(formatBytes('abc')).toBe('0 Б');
  });
});
