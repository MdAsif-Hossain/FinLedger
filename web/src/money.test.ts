import { expect, test } from 'vitest';
import { formatCents } from './money';

test('projected balances retain the sign and exact cents around zero', () => {
  expect(formatCents(-1n)).toBe('-0.01');
  expect(formatCents(-101n)).toBe('-1.01');
  expect(formatCents(0n)).toBe('0.00');
  expect(formatCents(10001n)).toBe('100.01');
});
